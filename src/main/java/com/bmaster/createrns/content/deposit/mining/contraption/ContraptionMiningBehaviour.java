package com.bmaster.createrns.content.deposit.mining.contraption;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSSoundEvents;
import com.bmaster.createrns.content.deposit.claiming.IDepositBlockClaimer;
import com.bmaster.createrns.content.deposit.mining.MinerEffectsGenerator;
import com.bmaster.createrns.content.deposit.mining.behaviour.MiningBehaviour;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.MinerEquipmentManager;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.infrastructure.ServerConfig;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.actors.psi.PortableStorageInterfaceMovement;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

import java.util.Set;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ContraptionMiningBehaviour extends MiningBehaviour {
    public static final BehaviourType<ContraptionMiningBehaviour> BEHAVIOUR_TYPE =
            new BehaviourType<>(CreateRNS.ID + ":contraption_mining");

    public final MinerBearingBlockEntity bearing;
    public @Nullable MinerEquipmentManager equipment;
    protected MinerEffectsGenerator effects;

    // Used by client to determine when a refresh is needed
    protected boolean wasAssembled = false;

    public ContraptionMiningBehaviour(MinerBearingBlockEntity bearing) {
        super(bearing, () -> bearing.getBlockState().getValue(DirectionalKineticBlock.FACING));
        this.bearing = bearing;
    }

    @Override
    public BehaviourType<?> getType() {
        return BEHAVIOUR_TYPE;
    }

    @Override
    public boolean canClaimDepositBlocks() {
        return isAssembled();
    }

    public boolean isRunning() {
        var mc = bearing.getMovedContraption();
        return bearing.isRunning() && mc != null && !mc.isStalled();
    }

    public boolean isAssembled() {
        return bearing.isRunning() && bearing.getMovedContraption() != null;
    }

    @Override
    public boolean isMining() {
        return isRunning() && super.isMining();
    }

    public boolean isMiningOrStalled() {
        return isAssembled() && super.isMining();
    }

    public boolean isTransferring() {
        var movedContraption = bearing.getMovedContraption();
        if (movedContraption == null || !movedContraption.isStalled()) return false;

        return movedContraption.getContraption().getActors().stream().anyMatch(actor -> {
            var context = actor.getRight();
            var behaviour = MovementBehaviour.REGISTRY.get(actor.getLeft().state());
            return behaviour instanceof PortableStorageInterfaceMovement
                    && context != null && !context.disabled && context.stall;
        });
    }

    @Override
    public @Nullable BlockPos getOperatingContact() {
        if (equipment == null && !refreshEquipment()) return null;
        return equipment.mineHeadTipPos;
    }

    @Override
    public @Nullable BlockPos getOperatingStart() {
        if (equipment == null && !refreshEquipment()) return null;
        return !isOperatingCrossSublevel()
                 ? equipment.mineHeadTipPos.relative(getOperatingDirection())
                 : crossSublevelStart;
    }

    @Override
    public @Nullable Set<Catalyst> getCatalysts() {
        if (equipment == null && !refreshEquipment()) return null;
        return equipment.catalysts;
    }

    @Override
    public void initialize() {
        super.initialize();
        var level = getLevel();
        assert level != null;
        if (level.isClientSide) effects = new MinerEffectsGenerator(bearing);
    }

    @Override
    public void unload() {
        super.unload();
        var level = getLevel();
        assert level != null;
        if (level.isClientSide && effects != null) effects.uninitialize();
    }

    @Override
    public void tick() {
        super.tick();
        var level = bearing.getLevel();
        assert level != null;
        if (level.isClientSide && effects != null) effects.tick();
    }

    @Override
    public void collect() {
        if (process == null || (equipment == null && !refreshEquipment())) return;
        var spoils = process.collect(stats);
        for (var output : spoils) output.ifItem(equipment::dropItem).ifFluid(equipment::storeFluid);
        if (!spoils.isEmpty()) {
            var level = getLevel();
            assert level != null;
            RNSSoundEvents.MINED.playServer(level, equipment.mineHeadTipPos);
            kBE.setChanged();
        }
    }

    @Override
    public @Nullable MinerSpec getSpec() {
        if (equipment == null && !refreshEquipment()) return null;

        var size = equipment.mineHeadSize;

        int radius = size.getMiningRadius();
        int depth = ServerConfig.MINING_DEPTH.get();

        var operatingDims = new OperatingDimensions(radius, depth);
        var detectionDims = new DetectionDimensions(size.crossSublevelDetectionRadius, size.crossSublevelDetectionLength,
                size.crossSublevelDetectionOffset);

        spec = new MinerSpec(operatingDims, detectionDims, ServerConfig.MINING_SPEED.get());

        return spec;
    }

    public void refresh() {
        var level = getLevel();
        assert level != null;
        if (level.isClientSide) return;

        // Make sure all items are collected before destroying existing process
        collect();

        if (canClaimDepositBlocks()) {
            claimDepositBlocks();
            claimCrossSublevelDepositBlocks();
        } else {
            // Get area before resetting the miner state
            var area = getOperatingBoundingBox();

            // Reset miner state
            setClaimedDepositBlocks(Set.of(), false);
            equipment = null;

            // Let other miners reclaim the cleared area
            if (area != null) IDepositBlockClaimer.reclaimArea(area, this);
        }
    }

    @Override
    public void read(CompoundTag nbt, HolderLookup.Provider provider, boolean clientPacket) {
        if (clientPacket) {
            refreshEquipment();
        }

        super.read(nbt, provider, clientPacket);

        var level = getLevel();
        if (clientPacket && level != null && level.isClientSide && effects != null) effects.refresh();
    }

    protected boolean refreshEquipment() {
        var ce = bearing.getMovedContraption();
        var level = getLevel();
        if (level == null) return false;
        if ((!level.isClientSide || wasAssembled) && (!bearing.isRunning() || ce == null)) {
            equipment = null;
            wasAssembled = false;
            return false;
        } else if ((!level.isClientSide || !wasAssembled) && bearing.isRunning() && ce != null) {
            try {
                equipment = MinerEquipmentManager.from((BearingContraption) ce.getContraption());
                wasAssembled = true;
                return true;
            } catch (IllegalStateException e) {
                CreateRNS.LOGGER.error("Failed to initialize miner equipment for miner at {},{},{}",
                        getPos().getX(), getPos().getY(), getPos().getZ());
                return false;
            }
        }
        return equipment != null;
    }

    @Override
    protected boolean tryReInitProcess() {
        boolean initialized = super.tryReInitProcess();
        var level = getLevel();
        if (level != null && level.isClientSide && initialized && effects != null) effects.refresh();
        return initialized;
    }
}
