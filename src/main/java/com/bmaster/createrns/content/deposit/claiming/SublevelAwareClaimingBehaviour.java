package com.bmaster.createrns.content.deposit.claiming;

import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapter;
import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapterHolder;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Set;
import java.util.function.Supplier;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public abstract class SublevelAwareClaimingBehaviour extends ClaimingBehaviour implements ISublevelAwareDepositClaimer {
    private boolean pendingCrossSublevel = false;
    protected boolean crossSublevel = false;
    protected @Nullable BlockPos crossSublevelStart = null;

    public SublevelAwareClaimingBehaviour(SmartBlockEntity sbe, Supplier<Direction> operatingDirection) {
        super(sbe, operatingDirection);
    }

    @Override
    public boolean isClaimingCrossSublevel() {
        return crossSublevel;
    }

    public void tick() {
        super.tick();
        var level = getLevel();
        if (level == null) return;

        if (!level.isClientSide) {
            refreshCrossSublevelClaim();
        }
    }

    @Override
    protected void beforeDepositBlocksClaimed() {
        super.beforeDepositBlocksClaimed();
        if (getLevel() == null) return;
        crossSublevel = pendingCrossSublevel;
    }

    public void releaseClaimedDepositBlocks() {
        pendingCrossSublevel = false;
        super.setClaimedDepositBlocks(null);
        crossSublevelStart = null;
    }

    @Override
    public void claimDepositBlocks() {
        pendingCrossSublevel = false;
        super.claimDepositBlocks();
    }

    @Override
    public void claimCrossSublevelDepositBlocks() {
        var level = getLevel();
        if (level == null || level.isClientSide || crossSublevelStart == null || !canClaimDepositBlocks() ||
                claimedDepositBlocks == null || (!crossSublevel && !claimedDepositBlocks.isEmpty())) return;

        pendingCrossSublevel = true;
        super.claimDepositBlocks();
    }

    protected void refreshCrossSublevelClaim() {
        var level = getLevel();
        var contact = getOperatingContact();
        var dimensions = getDetectionDimensions();
        if (level == null || level.isClientSide || contact == null || dimensions == null ||
                claimedDepositBlocks == null || (!crossSublevel && !claimedDepositBlocks.isEmpty())) return;

        var direction = getOperatingDirection();
        var adapter = OperatingSublevelAdapterHolder.getAdapter();
        var ownSublevel = OperatingSublevelAdapter.OperatingSublevel.of(level, contact);

        var detectedBlocks = adapter.getCrossSublevelDepositBlocks(level, ownSublevel, contact, direction, dimensions);
        if (crossSublevelStart == null && detectedBlocks.isEmpty()) return;
        if (crossSublevelStart != null && crossSublevelStart.equals(detectedBlocks.closest())) return;

        // Cross-sublevel start changed

        var area = getOperatingBoundingBox();

        // Release existing cross-sublevel claim if needed
        if (!claimedDepositBlocks.isEmpty()) {
            pendingCrossSublevel = false;
            setClaimedDepositBlocks(Set.of());
        }

        // Update operating source
        crossSublevelStart = detectedBlocks.closest();

        // Claim new blocks
        claimCrossSublevelDepositBlocks();

        // Let other miners reclaim the area
        if (area != null) IDepositClaimer.reclaimArea(area, this);
    }

    @Override
    public @Nullable OperatingSublevelAdapter.OperatingSublevel getSublevel() {
        var level = getLevel();
        var pos = getPos();
        if (level == null || pos == null) return null;
        return OperatingSublevelAdapter.OperatingSublevel.of(level, pos);
    }

    @Override
    public void write(CompoundTag nbt, HolderLookup.Provider provider, boolean clientPacket) {
        super.write(nbt, provider, clientPacket);
        if (!nbt.contains("claimer")) return;
        var cTag = nbt.getCompound("claimer");
        var start = getOperatingStart();
        if (claimedDepositBlocks != null && start != null) {
                cTag.putBoolean("cross_sublevel", crossSublevel);
                cTag.putLong("start", start.asLong());
        }
        nbt.put("claimer", cTag);
    }

    @Override
    protected void readDeferred() {
        var level = getLevel();
        if (pendingClaimerTag == null || level == null) return;
        var cTag = pendingClaimerTag.getA();
        boolean clientPacket = pendingClaimerTag.getB();
        int prevVersion = claimedBlocksVersion;

        pendingCrossSublevel = cTag.contains("start") && cTag.getBoolean("cross_sublevel");
        if (pendingCrossSublevel) crossSublevelStart = BlockPos.of(cTag.getLong("start"));

        super.readDeferred();

        // If a miner is moved to a different sublevel, it gets recreated with its nbt copied.
        // In such cases we have to ensure that the previously-claimed deposits are invalidated.
        if (!clientPacket && prevVersion != claimedBlocksVersion && claimedDepositBlocks != null && !pendingCrossSublevel) {
            var adapter = OperatingSublevelAdapterHolder.getAdapter();
            if (claimedDepositBlocks.isEmpty() || !adapter.isSameSublevel(level, getPos(),
                    level, claimedDepositBlocks.iterator().next())) {
                claimedDepositBlocks = null;
            }
        }
    }
}
