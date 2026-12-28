package com.bmaster.createrns.content.deposit.claiming;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapter.OperatingSublevel;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public abstract class ClaimingBehaviour extends BlockEntityBehaviour implements IDepositClaimer {
    protected final Supplier<Direction> operatingDirection;
    protected int claimedBlocksVersion = 0;
    protected @Nullable Set<BlockPos> claimedDepositBlocks = null;

    private final SmartBlockEntity sbe;
    // Defers claimer deserialization
    protected @Nullable Tuple<CompoundTag, Boolean> pendingClaimerTag = null;

    public abstract boolean canClaimDepositBlocks();

    protected abstract boolean isDepositBlockOperable(BlockPos pos);

    public ClaimingBehaviour(SmartBlockEntity sbe, Supplier<Direction> operatingDirection) {
        super(sbe);
        this.sbe = sbe;
        this.operatingDirection = operatingDirection;
    }

    @Override
    public void initialize() {
        var level = getLevel();
        assert level != null;
    }

    @Override
    public void unload() {
        var level = getLevel();
        assert level != null;

        DepositClaimerInstanceHolder.removeClaimer(this);
        level.invalidateCapabilities(getPos());
        if (level.isClientSide) DepositClaimerOutlineRenderer.removeClaimer(this);
    }

    @Override
    public @Nullable Set<BlockPos> getClaimedDepositBlocks() {
        return claimedDepositBlocks;
    }

    protected void beforeDepositBlocksClaimed() {
        var level = getLevel();
        if (level == null) return;
        DepositClaimerInstanceHolder.removeClaimer(this);
        if (level.isClientSide) DepositClaimerOutlineRenderer.removeClaimer(this);
    }

    @Override
    public void setClaimedDepositBlocks(@Nullable Set<BlockPos> claimedBlocks) {
        var level = getLevel();
        if (level == null) return;

        beforeDepositBlocksClaimed();
        claimedDepositBlocks = claimedBlocks;
        afterDepositBlocksClaimed();

        if (!level.isClientSide) {
            sbe.notifyUpdate();
        }
    }

    @Override
    public void claimDepositBlocks() {
        var level = getLevel();
        if (level == null || level.isClientSide || !canClaimDepositBlocks()) return;

        beforeDepositBlocksClaimed();
        claimedDepositBlocks = getClaimableDepositVein().stream()
                .filter(this::isDepositBlockOperable)
                .collect(Collectors.toSet());
        afterDepositBlocksClaimed();

        var pos = getPos();
        CreateRNS.LOGGER.trace("Operator at {}, {}, {} claimed {} deposit blocks",
                pos.getX(), pos.getY(), pos.getZ(), claimedDepositBlocks.size());

        sbe.notifyUpdate();
    }

    protected void afterDepositBlocksClaimed() {
        var level = getLevel();
        if (level == null) return;
        claimedBlocksVersion++;
        DepositClaimerInstanceHolder.addClaimer(this);
        if (level.isClientSide) {
            DepositClaimerOutlineRenderer.addClaimer(this);
            DepositClaimerOutlineRenderer.flashOutline();
        }
    }

    @Override
    public void write(CompoundTag nbt, Provider provider, boolean clientPacket) {
        super.write(nbt, provider, clientPacket);

        var cTag = new CompoundTag();

        if (claimedDepositBlocks != null) {
            cTag.putLongArray("claimed_blocks", claimedDepositBlocks.stream()
                    .mapToLong(BlockPos::asLong)
                    .toArray());
        }
        if (clientPacket) {
            cTag.putInt("claimed_blocks_version", claimedBlocksVersion);
        }

        nbt.put("claimer", cTag);
    }

    @Override
    public void read(CompoundTag nbt, Provider provider, boolean clientPacket) {
        super.read(nbt, provider, clientPacket);

        if (!(nbt.get("claimer") instanceof CompoundTag cTag)) return;
        pendingClaimerTag = new Tuple<>(cTag, clientPacket);
    }

    protected void readDeferred() {
        var level = getLevel();
        if (pendingClaimerTag == null || level == null) return;
        var cTag = pendingClaimerTag.getA();
        boolean clientPacket = pendingClaimerTag.getB();
        pendingClaimerTag = null;

        // If the tag exists (even if empty), the claimer has finished claiming.
        Set<BlockPos> newlyClaimedBlocks = null;
        if (cTag.get("claimed_blocks") instanceof LongArrayTag claimedArr) {
            newlyClaimedBlocks = claimedArr.stream()
                    .map(a -> BlockPos.of(a.getAsLong()))
                    .collect(Collectors.toSet());
        }

        boolean hasVersion = cTag.contains("claimed_blocks_version");
        int version = cTag.getInt("claimed_blocks_version");
        if (clientPacket && hasVersion && claimedBlocksVersion == version &&
                Objects.equals(newlyClaimedBlocks, claimedDepositBlocks)) {
            return;
        }

        setClaimedDepositBlocks(newlyClaimedBlocks);
        if (hasVersion) claimedBlocksVersion = version;

        if (!clientPacket) enforceExclusiveClaim();
    }

    @Override
    public void tick() {
        super.tick();
        var level = getLevel();
        if (level == null) return;

        if (pendingClaimerTag != null) readDeferred();

        if (level.isClientSide) return;

        if (claimedDepositBlocks == null) {
            claimDepositBlocks();
        }
    }

    @Override
    public BlockPos getBlockPos() {
        return getPos();
    }

    @Override
    public Direction getOperatingDirection() {
        return operatingDirection.get();
    }

    @Override
    public @Nullable Level getLevel() {
        return sbe.getLevel();
    }

    /// Go through claimed blocks of intersecting claimers and ensure none of them claim the same blocks as us.
    /// If they do, force them to drop the claim to those blocks.
    protected void enforceExclusiveClaim() {
        var area = getOperatingBoundingBox();
        if (area == null || claimedDepositBlocks == null || claimedDepositBlocks.isEmpty()) return;
        for (var claimer : DepositClaimerInstanceHolder.getInstancesWithIntersectingArea(area, this)) {
            var otherClaimedBlocks = claimer.getClaimedDepositBlocks();
            if (otherClaimedBlocks == null || otherClaimedBlocks.isEmpty()) continue;

            var otherClaimedBlocksExclusive = new HashSet<>(otherClaimedBlocks);
            otherClaimedBlocksExclusive.removeAll(claimedDepositBlocks);
            if (otherClaimedBlocks.size() == otherClaimedBlocksExclusive.size()) continue;

            claimer.setClaimedDepositBlocks(otherClaimedBlocksExclusive);
        }
    }
}
