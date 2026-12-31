package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import com.bmaster.createrns.CreateRNS;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MineHeadLayerGameTest {
    private static final BlockPos START = new BlockPos(-7, 20, 13);
    private static final int SMALL_LAYER_SIZE = 9;
    private static final int LARGE_LAYER_SIZE = 21;
    private static final int HUGE_LAYER_SIZE = 45;

    @GameTest(template = "empty16x16")
    public void layerIncludesIntersectingBlocksAndExcludesCircleCorners(GameTestHelper helper) {
        var small = MineHeadSize.SMALL.getMinedLayer(START, Direction.UP);
        var large = MineHeadSize.LARGE.getMinedLayer(START, Direction.UP);
        var huge = MineHeadSize.HUGE.getMinedLayer(START, Direction.UP);
        helper.assertValueEqual(small.size(), SMALL_LAYER_SIZE, "small head layer size");
        helper.assertValueEqual(large.size(), LARGE_LAYER_SIZE, "large head layer size");
        helper.assertValueEqual(huge.size(), HUGE_LAYER_SIZE, "huge head layer size");
        helper.assertTrue(small.contains(START.offset(1, 0, 1)),
                "Include blocks whose cubes intersect the disk even if their centers are outside");
        helper.assertFalse(small.contains(START.offset(2, 0, 0)), "Small radius must exclude distant blocks");
        helper.assertTrue(large.containsAll(small), "The large layer must contain the small layer");
        helper.assertFalse(large.contains(START.offset(2, 0, 2)), "The large disk must exclude its square corners");
        helper.assertTrue(huge.containsAll(large), "The huge layer must contain the large layer");
        helper.assertFalse(huge.contains(START.offset(3, 0, 3)), "The huge disk must exclude its square corners");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void layerIsCenteredAndPerpendicularForEveryDirection(GameTestHelper helper) {
        for (var direction : Direction.values()) {
            var layer = MineHeadSize.LARGE.getMinedLayer(START, direction);
            helper.assertTrue(layer.contains(START), "Every layer must include its starting block");
            helper.assertValueEqual(layer.size(), LARGE_LAYER_SIZE, "layer size facing " + direction);
            helper.assertValueEqual(layer, MineHeadSize.LARGE.getMinedLayer(START, direction.getOpposite()),
                    "Opposite directions must select the same plane");
            for (var pos : layer) {
                helper.assertValueEqual(direction.getAxis().choose(pos.getX(), pos.getY(), pos.getZ()),
                        direction.getAxis().choose(START.getX(), START.getY(), START.getZ()),
                        "Every block must lie in the starting block's plane");
            }
            helper.assertFalse(layer.contains(START.relative(direction)), "The next layer must be excluded");
        }
        helper.succeed();
    }
}
