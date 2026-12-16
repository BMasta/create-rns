package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.infrastructure.ServerConfig;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.function.IntSupplier;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public enum MineHeadSize implements StringRepresentable {
    SMALL(
            ServerConfig.SMALL_MINING_RADIUS::get,
            0,
            1,
            0,
            "block/mine_head",
            "block/mine_head",
            1,
            0f,
            0.25f,
            0.8f,
            0.35f),
    LARGE(
            ServerConfig.LARGE_MINING_RADIUS::get,
            3 * 3,
            3,
            1,
            "block/mine_head_large",
            "block/mine_head_large",
            2,
            0.248f,
            0.5f,
            1.7f,
            0.2f),
    HUGE(
            ServerConfig.HUGE_MINING_RADIUS::get,
            (5 * 5 - 4) * 2 + 5,
            5,
            3,
            "block/mine_head_huge",
            "block/mine_head_huge",
            3.63f,
            0.3604f,
            0.8f,
            3.3f,
            -0.4f);

    public final int materialCount;

    public final int particleCount;
    public final int tipOffset;
    public final ResourceLocation model;
    public final ResourceLocation texture;
    public final float modelScale;
    public final float modelOffset;

    public final float crossSublevelDetectionRadius;
    public final float crossSublevelDetectionLength;
    public final float crossSublevelDetectionOffset;

    private final IntSupplier miningRadius;

    MineHeadSize(
            IntSupplier miningRadius, int materialCount, int particleCount, int tipOffset,
            String modelPath, String texturePath, float modelScale, float modelOffset,
            float crossSublevelDetectionRadius, float crossSublevelDetectionLength, float crossSublevelDetectionOffset
    ) {
        this.miningRadius = miningRadius;
        this.materialCount = materialCount;
        this.particleCount = particleCount;
        this.tipOffset = tipOffset;
        this.model = CreateRNS.asResource(modelPath);
        this.texture = CreateRNS.asResource(texturePath);
        this.modelScale = modelScale;
        this.modelOffset = modelOffset;
        this.crossSublevelDetectionRadius = crossSublevelDetectionRadius;
        this.crossSublevelDetectionLength = crossSublevelDetectionLength;
        this.crossSublevelDetectionOffset = crossSublevelDetectionOffset;
    }

    public int getMiningRadius() {
        return miningRadius.getAsInt();
    }

    public BlockPos getControllerPos(BlockPos tipPos, Direction facing) {
        return tipPos.relative(facing.getOpposite(), tipOffset);
    }

    public BlockPos getTipPos(BlockPos controllerPos, Direction facing) {
        return controllerPos.relative(facing, tipOffset);
    }

    public List<BlockPos> getOccupiedPositions(BlockPos controllerPos, Direction direction) {
        List<BlockPos> positions = new ArrayList<>();
        Direction u = getUDirection(direction);
        Direction v = getVDirection(direction);
        switch (this) {
            case SMALL -> positions.add(controllerPos);
            case LARGE -> {
                addSquareLayer(positions, controllerPos, u, v, 1, true);
                positions.add(controllerPos.relative(direction));
            }
            case HUGE -> {
                addSquareLayer(positions, controllerPos, u, v, 2, false);
                addSquareLayer(positions, controllerPos.relative(direction), u, v, 2, false);
                addSquareLayer(positions, controllerPos.relative(direction, 2), u, v, 1, false);
                positions.add(controllerPos.relative(direction, 3));
            }
        }
        return positions;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    private static Direction getUDirection(Direction direction) {
        return switch (direction.getAxis()) {
            case X -> Direction.UP;
            case Y, Z -> Direction.EAST;
        };
    }

    private static Direction getVDirection(Direction direction) {
        return switch (direction.getAxis()) {
            case X, Y -> Direction.SOUTH;
            case Z -> Direction.UP;
        };
    }

    private static BlockPos offsetInPlane(BlockPos pos, Direction u, int du, Direction v, int dv) {
        return pos.offset(
                u.getStepX() * du + v.getStepX() * dv,
                u.getStepY() * du + v.getStepY() * dv,
                u.getStepZ() * du + v.getStepZ() * dv
        );
    }

    private static void addSquareLayer(
            List<BlockPos> positions, BlockPos center, Direction u, Direction v, int radius, boolean addCorners
    ) {
        for (int du = -radius; du <= radius; du++) {
            for (int dv = -radius; dv <= radius; dv++) {
                if (!addCorners && Math.abs(du) == radius && Math.abs(dv) == radius) continue;
                positions.add(offsetInPlane(center, u, du, v, dv));
            }
        }
    }
}
