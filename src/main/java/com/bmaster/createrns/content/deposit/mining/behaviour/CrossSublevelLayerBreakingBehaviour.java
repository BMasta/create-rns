package com.bmaster.createrns.content.deposit.mining.behaviour;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSTags;
import com.bmaster.createrns.content.deposit.mining.contraption.MinerBearingBlockEntity;
import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapter.OperatingSublevel;
import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapterHolder;
import com.bmaster.createrns.infrastructure.ServerConfig;
import com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.utility.BlockHelper;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.LinkedHashMap;
import java.util.Map;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class CrossSublevelLayerBreakingBehaviour extends BlockEntityBehaviour {
    public static final BehaviourType<CrossSublevelLayerBreakingBehaviour> TYPE =
            new BehaviourType<>(CreateRNS.ID + ":cross_sublevel_layer_breaking");
    private static final int BREAK_STAGES = 10;
    private static final float RPM_PER_BREAK_SPEED = 1000f;

    public static boolean canClear(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        var state = level.getBlockState(pos);
        return !state.hasBlockEntity() && level.getBlockEntity(pos) == null &&
                !state.is(RNSTags.RNSBlockTags.DEPOSIT_BLOCKS) &&
                BlockBreakingKineticBlockEntity.isBreakable(state, state.getDestroySpeed(level, pos));
    }

    private final MinerBearingBlockEntity bearing;
    private final Map<BlockPos, BlockState> layer = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> breakerIds = new LinkedHashMap<>();
    private @Nullable BlockPos center;
    private int progress;
    private int ticksUntilNextProgress;

    public CrossSublevelLayerBreakingBehaviour(MinerBearingBlockEntity bearing) {
        super(bearing);
        this.bearing = bearing;
    }

    @Override
    public BehaviourType<?> getType() {
        return TYPE;
    }

    public @Nullable BlockPos getCenter() {
        return center;
    }

    public int getProgress() {
        return progress;
    }

    @Override
    public void tick() {
        super.tick();
        var level = getWorld();
        if (level == null || level.isClientSide) return;
        if (!ServerConfig.MINE_HEAD_BREAKS_BLOCKS.get()) {
            reset();
            return;
        }
        var adapter = OperatingSublevelAdapterHolder.getAdapter();
        var mining = bearing.miningBehaviour;
        var ownSublevel = adapter.getOperatingSublevel(level, getPos());

        // Abandon the current operation
        if (!mining.isAssembled() || ownSublevel.identity().equals(OperatingSublevel.MAIN_ID)) {
            reset();
            return;
        }

        // Operation paused
        if (!mining.isRunning() || !bearing.isSpeedRequirementFulfilled() || bearing.getSpeed() == 0) return;

        // Determine the direction and center of the cleared layer
        var contact = mining.getOperatingContact();
        var dimensions = mining.getDetectionDimensions();
        var equipment = mining.equipment;
        if (contact == null || dimensions == null || equipment == null) {
            reset();
            return;
        }
        var direction = mining.getOperatingDirection();
        var detected = adapter.getCrossSublevelBlocks(level, ownSublevel, contact, direction, dimensions,
                pos -> canClear(level, pos));
        if (center != null && !detected.contains(center)) reset();
        if (center == null) center = detected.closest();
        if (center == null) return;

        // Block state changes reset the operation
        boolean changed = layer.entrySet().stream().anyMatch(entry ->
                !canClear(level, entry.getKey()) || !level.getBlockState(entry.getKey()).equals(entry.getValue()));
        if (changed) {
            var previousCenter = center;
            reset();
            center = previousCenter;
        }

        // Determine the cleared layer in the first tick of each operation.
        if (layer.isEmpty()) {
            var layerDirection = adapter.getLogicalDirection(level, contact, center, direction);
            var targetSublevel = adapter.getOperatingSublevel(level, center);
            var positions = equipment.mineHeadSize.getMinedLayer(center, layerDirection);
            for (var pos : positions) {
                if (!canClear(level, pos) || !adapter.getOperatingSublevel(level, pos).equals(targetSublevel)) continue;
                layer.put(pos, level.getBlockState(pos));
                breakerIds.put(pos, -BlockBreakingKineticBlockEntity.NEXT_BREAKER_ID.incrementAndGet());
            }
            if (layer.isEmpty()) {
                reset();
                return;
            }
        }
        if (ticksUntilNextProgress < 0 || ticksUntilNextProgress-- > 0) return;

        // Hardness is determined by the toughest block in the layer (excluding the skipped blocks)
        float hardness = 0;
        var toughest = layer.keySet().iterator().next();
        for (var entry : layer.entrySet()) {
            float curHardness = entry.getValue().getDestroySpeed(level, entry.getKey());
            if (curHardness <= hardness) continue;
            hardness = curHardness;
            toughest = entry.getKey();
        }

        // Update the break progress on the layer blocks
        float breakSpeed = Math.abs(bearing.getSpeed() / RPM_PER_BREAK_SPEED);
        progress += Mth.clamp((int) (breakSpeed / hardness), 1, BREAK_STAGES - progress);
        level.playSound(null, getPos(), layer.get(toughest).getSoundType(level, toughest, null).getHitSound(),
                SoundSource.BLOCKS, .25f, 1);
        if (progress < BREAK_STAGES) {
            ticksUntilNextProgress = (int) (hardness / breakSpeed);
            breakerIds.forEach((pos, id) -> level.destroyBlockProgress(id, pos, progress));
            return;
        }

        // Destroy blocks once the operation is finished. Blocks changed mid-operation are skipped.
        for (var entry : layer.entrySet()) {
            var pos = entry.getKey();
            if (!canClear(level, pos) || !level.getBlockState(pos).equals(entry.getValue())) continue;
            BlockHelper.destroyBlock(level, pos, 1f, equipment::dropItem);
        }
        reset();
        // Let lazy tick start the next operation
        ticksUntilNextProgress = -1;
    }

    @Override
    public void lazyTick() {
        super.lazyTick();
        // Start the next operation
        if (ticksUntilNextProgress == -1) ticksUntilNextProgress = 1;
    }

    /// Abandon the current operation
    public void reset() {
        var level = getWorld();
        if (level != null && !level.isClientSide) {
            breakerIds.forEach((pos, id) -> level.destroyBlockProgress(id, pos, -1));
        }
        layer.clear();
        breakerIds.clear();
        center = null;
        progress = 0;
        ticksUntilNextProgress = 0;
    }

    @Override
    public void unload() {
        reset();
        super.unload();
    }

    @Override
    public void destroy() {
        reset();
        super.destroy();
    }
}
