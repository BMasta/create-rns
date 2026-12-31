package com.bmaster.createrns.content.deposit.mining.behaviour;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSDeposits;
import com.bmaster.createrns.util.MinerSetupBuilder;
import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class CrossSublevelLayerBreakingBehaviourGameTest {
    private static final int TEST_RPM = 128;
    private static final BlockPos START = new BlockPos(5, 2, 5);

    @GameTest(template = "empty16x16")
    public void excludesDepositsBlockEntitiesUnbreakableAirAndFluids(GameTestHelper helper) {
        var states = new BlockState[] {
                Blocks.AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.BEDROCK.defaultBlockState(),
                Blocks.CHEST.defaultBlockState(), RNSDeposits.IRON_DEPOSIT.getDefaultState()
        };
        var pos = helper.absolutePos(START);
        for (var state : states) {
            helper.setBlock(START, state);
            helper.assertFalse(CrossSublevelLayerBreakingBehaviour.canClear(helper.getLevel(), pos),
                    "Clearing must skip " + state);
        }
        helper.setBlock(START, Blocks.STONE.defaultBlockState());
        helper.assertTrue(CrossSublevelLayerBreakingBehaviour.canClear(helper.getLevel(), pos), "Stone must be eligible");
        helper.succeed();
    }

    @GameTest(template = "empty16x16", timeoutTicks = 15)
    public void mainLevelBearingsDoNotClearObstacles(GameTestHelper helper) {
        var miner = MinerSetupBuilder.create(helper).bearing(5, 5, 5)
                .part(AllBlocks.ANDESITE_CASING.getDefaultState(), 5, 4, 5)
                .head(5, 3, 5).deposit(14, 2, 14).place();
        helper.setBlock(START, Blocks.IRON_BLOCK.defaultBlockState());
        miner.assemble(TEST_RPM);

        helper.runAtTickTime(2, () -> {
            helper.assertTrue(miner.isRunning(), "Test miner must be assembled and running");
            helper.assertTrue(miner.bearing().isSpeedRequirementFulfilled(),
                    "Test miner must meet the speed requirement");
        });
        helper.runAtTickTime(8, () -> {
            var clearing = miner.bearing().crossSublevelLayerBreakingBehaviour;
            helper.assertTrue(clearing.getCenter() == null, "Main-level bearings must not select a clearing center");
            helper.assertValueEqual(clearing.getProgress(), 0, "main-level bearing clearing progress");
            helper.assertTrue(helper.getBlockState(START).is(Blocks.IRON_BLOCK),
                    "Main-level bearings must not destroy obstacles");
            helper.succeed();
        });
    }
}
