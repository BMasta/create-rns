package com.bmaster.createrns.util;

import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

public class MineHeadTestHelper {
    public static final BlockPos CONTROLLER = new BlockPos(8, 7, 8);
    public static final BlockPos BEARING = CONTROLLER.above();
    private static final BlockState[] MATERIALS = {
            Blocks.IRON_BLOCK.defaultBlockState(),
            Blocks.GOLD_BLOCK.defaultBlockState(),
            Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
            Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
            Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z)
    };

    /** Independent fixture geometry: do not obtain expected positions from the production enumerator. */
    public static Map<BlockPos, BlockState> materials(MineHeadSize size, Direction facing) {
        var result = new LinkedHashMap<BlockPos, BlockState>();
        int layers = size == MineHeadSize.HUGE ? 3 : 1;
        var u = facing.getAxis() == Direction.Axis.X ? Direction.UP : Direction.EAST;
        var v = facing.getAxis() == Direction.Axis.Z ? Direction.UP : Direction.SOUTH;
        for (int layer = 0; layer < layers; layer++) {
            int radius = size == MineHeadSize.HUGE && layer < 2 ? 2 : 1;
            for (int x = -radius; x <= radius; x++) {
                for (int y = -radius; y <= radius; y++) {
                    if (size == MineHeadSize.HUGE && Math.abs(x) == radius && Math.abs(y) == radius) continue;
                    var pos = CONTROLLER.relative(facing, layer).relative(u, x).relative(v, y);
                    result.put(pos, MATERIALS[result.size() % MATERIALS.length]);
                }
            }
        }
        // Unique controller material catches omission of replaced_material from the catalyst counts.
        result.put(CONTROLLER, Blocks.DIAMOND_BLOCK.defaultBlockState());
        return result;
    }

    public static MinerSetup miner(GameTestHelper helper, MineHeadSize size) {
        var tip = CONTROLLER.relative(Direction.DOWN, size.tipOffset);
        var builder = MinerSetupBuilder.create(helper)
                .bearing(BEARING.getX(), BEARING.getY(), BEARING.getZ())
                .head(tip.getX(), tip.getY(), tip.getZ())
                .deposit(8, 1, 8);
        materials(size, Direction.DOWN).forEach((pos, state) ->
                builder.part(state, pos.getX(), pos.getY(), pos.getZ()));
        return builder.place();
    }
}
