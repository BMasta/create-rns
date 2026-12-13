package com.bmaster.createrns.comprehensive;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.RNSTags.RNSBlockTags;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.MinerEquipmentManager;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlock;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadBlockEntity;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalyst;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.MineHeadTestHelper;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MineHeadMaterialsGameTest {
    private enum BrokenPosition { CONTROLLER, PART, TIP }

    @GameTest(template = "empty16x16")
    public void materialTagIncludesIronAndMixedMaterialFixtures(GameTestHelper helper) {
        // Main and test resources share one mod pack, so the test file must include built-in materials too.
        for (var block : List.of(Blocks.IRON_BLOCK, Blocks.GOLD_BLOCK, Blocks.DIAMOND_BLOCK, Blocks.OAK_LOG)) {
            helper.assertTrue(block.defaultBlockState().is(RNSBlockTags.MINE_HEAD_MATERIALS),
                    "Mine head material tag must include fixture block " + block);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void breakingControllerRestoresMixedMaterialsInEveryDirection(GameTestHelper helper) {
        checkTeardown(helper, BrokenPosition.CONTROLLER, false);
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void breakingPartRestoresMixedMaterialsInEveryDirection(GameTestHelper helper) {
        checkTeardown(helper, BrokenPosition.PART, false);
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void breakingTipRestoresMixedMaterialsInEveryDirection(GameTestHelper helper) {
        checkTeardown(helper, BrokenPosition.TIP, false);
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void savedMaterialsRestoreIntoFreshBlockEntity(GameTestHelper helper) {
        checkTeardown(helper, BrokenPosition.PART, true);
        helper.succeed();
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void largeMixedHeadPreservesMaterialsThroughContraption(GameTestHelper helper) {
        checkContraption(helper, MineHeadSize.LARGE);
    }

    @GameTest(template = "empty16x16", timeoutTicks = 20)
    public void hugeMixedHeadPreservesMaterialsThroughContraption(GameTestHelper helper) {
        checkContraption(helper, MineHeadSize.HUGE);
    }

    @GameTest(template = "empty16x16")
    public void untaggedMaterialPreventsFormation(GameTestHelper helper) {
        checkRejectedMaterial(helper, Blocks.DIRT.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void taggedBlockEntityPreventsFormation(GameTestHelper helper) {
        helper.assertTrue(Blocks.CHEST.defaultBlockState().is(RNSBlockTags.MINE_HEAD_MATERIALS),
                "Test tag deliberately includes a block with a block entity");
        checkRejectedMaterial(helper, Blocks.CHEST.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void untaggedBlockEntityPreventsFormation(GameTestHelper helper) {
        helper.assertFalse(Blocks.BARREL.defaultBlockState().is(RNSBlockTags.MINE_HEAD_MATERIALS),
                "Barrels must not be in the test material tag");
        checkRejectedMaterial(helper, Blocks.BARREL.defaultBlockState());
        helper.succeed();
    }

    private static void checkTeardown(GameTestHelper helper, BrokenPosition brokenPosition, boolean reload) {
        var controller = MineHeadTestHelper.CONTROLLER;
        for (var size : List.of(MineHeadSize.LARGE, MineHeadSize.HUGE)) {
            for (var facing : Direction.values()) {
                var expected = MineHeadTestHelper.materials(size, facing);
                var tip = controller.relative(facing, size.tipOffset);
                expected.forEach(helper::setBlock);
                helper.setBlock(tip, MineHeadBlock.withConnectedDirection(RNSBlocks.MINE_HEAD.getDefaultState(), facing));
                helper.assertTrue(helper.getBlockState(controller).is(RNSBlocks.MINE_HEAD.get()),
                        "Expected " + size + " controller for " + facing + "; check material tag membership");
                CodecHelper.assertValueEqual(helper, helper.getBlockState(controller).getValue(MineHeadBlock.SIZE), size,
                        "Formed size for " + facing);
                for (var pos : expected.keySet()) {
                    if (pos.equals(controller)) continue;
                    helper.assertTrue(helper.getBlockState(pos).is(RNSBlocks.MINE_HEAD_PART.get()),
                            "Material was replaced by a part at " + pos);
                }
                if (reload) {
                    var level = helper.getLevel();
                    var absolute = helper.absolutePos(controller);
                    var original = level.getBlockEntity(absolute);
                    helper.assertTrue(original != null, "Controller block entity exists");
                    var restored = BlockEntity.loadStatic(absolute, original.getBlockState(),
                            original.saveWithFullMetadata());
                    CodecHelper.assertInstanceOf(helper, MineHeadBlockEntity.class, restored, "Restored controller");
                    level.removeBlockEntity(absolute);
                    level.setBlockEntity(restored);
                }
                var part = expected.keySet().stream().filter(pos -> !pos.equals(controller)).findFirst().orElseThrow();
                var broken = switch (brokenPosition) {
                    case CONTROLLER -> controller;
                    case PART -> part;
                    case TIP -> tip;
                };
                helper.getLevel().destroyBlock(helper.absolutePos(broken), false);
                assertRestored(helper, expected, tip, facing);
                // Remove the small head before clearing materials; each iteration starts from an empty fixture.
                helper.setBlock(tip, Blocks.AIR);
                expected.keySet().forEach(pos -> helper.setBlock(pos, Blocks.AIR));
            }
        }
    }

    private static void checkContraption(GameTestHelper helper, MineHeadSize size) {
        var miner = MineHeadTestHelper.miner(helper, size);
        miner.assemble(1);
        helper.runAtTickTime(1, () -> {
            helper.assertTrue(miner.isRunning(), "Mixed-material head assembled into a miner");
            var contraption = (BearingContraption) miner.bearing().getMovedContraption().getContraption();
            var equipment = MinerEquipmentManager.from(contraption);
            var sizeCatalysts = equipment.catalysts.stream().filter(MineHeadSizeCatalyst.class::isInstance)
                    .map(MineHeadSizeCatalyst.class::cast).toList();
            CodecHelper.assertValueEqual(helper, sizeCatalysts.size(), 1, "Equipment supplies exactly one size catalyst");
            CodecHelper.assertValueEqual(helper, sizeCatalysts.get(0).size, size,
                    "Size catalyst reflects the assembled mine head");

            miner.bearing().disassemble();
            var controller = MineHeadTestHelper.CONTROLLER;
            CodecHelper.assertValueEqual(helper, helper.getBlockState(controller).getValue(MineHeadBlock.SIZE), size,
                    "Disassembled head retains its size");
            helper.getLevel().destroyBlock(helper.absolutePos(controller), false);
            assertRestored(helper, MineHeadTestHelper.materials(size, Direction.DOWN),
                    controller.relative(Direction.DOWN, size.tipOffset), Direction.DOWN);
            helper.succeed();
        });
    }

    private static void checkRejectedMaterial(GameTestHelper helper, BlockState rejected) {
        var expected = MineHeadTestHelper.materials(MineHeadSize.LARGE, Direction.DOWN);
        expected.put(MineHeadTestHelper.CONTROLLER, rejected);
        expected.forEach(helper::setBlock);
        var tip = MineHeadTestHelper.CONTROLLER.below();
        helper.setBlock(tip, MineHeadBlock.withConnectedDirection(RNSBlocks.MINE_HEAD.getDefaultState(), Direction.DOWN));
        assertRestored(helper, expected, tip, Direction.DOWN);
    }

    private static void assertRestored(GameTestHelper helper, Map<BlockPos, BlockState> expected,
                                       BlockPos tip, Direction facing) {
        expected.forEach((pos, state) -> CodecHelper.assertValueEqual(helper, helper.getBlockState(pos), state,
                "Exact restored material state at " + pos));
        CodecHelper.assertValueEqual(helper, helper.getBlockState(tip),
                MineHeadBlock.withConnectedDirection(RNSBlocks.MINE_HEAD.getDefaultState(), facing),
                "Restored small head");
    }
}
