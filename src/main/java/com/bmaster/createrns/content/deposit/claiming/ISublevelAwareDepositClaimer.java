package com.bmaster.createrns.content.deposit.claiming;

import com.bmaster.createrns.content.deposit.operating.sublevel.OperatingSublevelAdapter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import javax.annotation.Nullable;

public interface ISublevelAwareDepositClaimer extends IDepositClaimer {
    static AABB createCrossSublevelDetectionArea(
            BlockPos contact, Direction operatingDirection, DetectionDimensions detectionDimensions
    ) {
        var center = contact.getCenter().relative(operatingDirection, detectionDimensions.detectionOffset());
        var halfLength = detectionDimensions.detectionLength() / 2;
        var xRadius = operatingDirection.getAxis() == Direction.Axis.X ? halfLength : detectionDimensions.detectionRadius();
        var yRadius = operatingDirection.getAxis() == Direction.Axis.Y ? halfLength : detectionDimensions.detectionRadius();
        var zRadius = operatingDirection.getAxis() == Direction.Axis.Z ? halfLength : detectionDimensions.detectionRadius();
        return new AABB(
                center.x - xRadius,
                center.y - yRadius,
                center.z - zRadius,
                center.x + xRadius,
                center.y + yRadius,
                center.z + zRadius
        );
    }

    boolean isClaimingCrossSublevel();

    @Nullable OperatingSublevelAdapter.OperatingSublevel getSublevel();

    @Nullable DetectionDimensions getDetectionDimensions();

    void claimCrossSublevelDepositBlocks();
}
