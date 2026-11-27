package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.CreateRNS;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MiningStatsGameTest {
    @GameTest(template = "empty16x16", timeoutTicks = MiningStats.UPTIME_GRACE_PERIOD_TICKS + 5)
    public void uptimeStartsOnFirstTickAfterGracePeriod(GameTestHelper helper) {
        var provider = helper.getLevel().registryAccess();
        var stats = new MiningStats();
        helper.assertFalse(stats.updateUptime(true), "A stopped miner should ignore ticks");
        stats.start();
        for (int i = 1; i < MiningStats.UPTIME_GRACE_PERIOD_TICKS; i++) {
            helper.assertFalse(stats.updateUptime(i % 2 == 0), "Grace-period ticks should be excluded");
        }
        var saved = stats.serializeNBT(provider, false);
        helper.runAtTickTime(MiningStats.UPTIME_GRACE_PERIOD_TICKS + 1, () -> {
            var restored = new MiningStats();
            restored.deserializeNBT(provider, saved, false);
            helper.assertFalse(restored.updateUptime(true), "The last grace tick should survive a reload");
            helper.assertTrue(restored.getUptime().isEmpty(), "Time spent unloaded should add no samples");
            helper.assertTrue(restored.updateUptime(true), "The first active tick after grace should count");
            restored.updateUptime(false);
            helper.assertValueEqual(restored.getUptime().orElseThrow(), 0.5d, "One active and one idle tick");
            helper.succeed();
        });
    }
}
