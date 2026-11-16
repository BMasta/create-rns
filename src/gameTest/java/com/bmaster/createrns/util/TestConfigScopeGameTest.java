package com.bmaster.createrns.util;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.infrastructure.ServerConfig;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class TestConfigScopeGameTest {
    private static final int OUTER_RPM = 512;
    private static final int INNER_RPM = 1024;

    @GameTest(template = "empty16x16")
    public void overridesSurviveCacheResetAndRestoreAfterFailure(GameTestHelper helper) throws IOException {
        var config = ConfigTracker.INSTANCE.fileMap().values().stream()
                .filter(entry -> entry.getSpec() == ServerConfig.SPEC)
                .findFirst().orElseThrow();
        var fileBefore = Files.readAllBytes(config.getFullPath());
        var backingBefore = new TomlWriter().writeToString(config.getConfigData());
        boolean previousValue = ServerConfig.INFINITE_DEPOSITS.get();
        var expectedFailure = new IllegalStateException("Simulated test failure");

        try {
            try (var ignored = TestConfigScope.open(ServerConfig.SPEC)) {
                ServerConfig.INFINITE_DEPOSITS.set(!previousValue);
                // Forge's file watcher clears the spec's caches when it reloads the original config.
                ServerConfig.SPEC.afterReload();
                CodecHelper.assertValueEqual(helper, ServerConfig.INFINITE_DEPOSITS.get(), !previousValue,
                        "in-memory override after a config cache reset");
                CodecHelper.assertValueEqual(helper, new TomlWriter().writeToString(config.getConfigData()),
                        backingBefore, "original config while the override is active");
                helper.assertTrue(Arrays.equals(fileBefore, Files.readAllBytes(config.getFullPath())),
                        "Applying an override must not save the config file");
                throw expectedFailure;
            }
        } catch (IllegalStateException exception) {
            if (exception != expectedFailure) throw exception;
        }

        CodecHelper.assertValueEqual(helper, ServerConfig.INFINITE_DEPOSITS.get(), previousValue,
                "config restored after a test failure");
        helper.assertTrue(Arrays.equals(fileBefore, Files.readAllBytes(config.getFullPath())),
                "Restoring an override must not save the config file");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void nestedScopesIsolateCreateSubConfigs(GameTestHelper helper) throws IOException {
        var spec = AllConfigs.server().specification;
        var config = ConfigTracker.INSTANCE.fileMap().values().stream()
                .filter(entry -> entry.getSpec() == spec)
                .findFirst().orElseThrow();
        var fileBefore = Files.readAllBytes(config.getFullPath());
        var backingBefore = new TomlWriter().writeToString(config.getConfigData());
        var maxRpm = AllConfigs.server().kinetics.maxRotationSpeed;
        int previousRpm = maxRpm.get();
        boolean previousInfiniteDeposits = ServerConfig.INFINITE_DEPOSITS.get();

        try (var outer = TestConfigScope.open(spec)) {
            maxRpm.set(OUTER_RPM);
            try (var inner = TestConfigScope.open(spec, ServerConfig.SPEC)) {
                maxRpm.set(INNER_RPM);
                ServerConfig.INFINITE_DEPOSITS.set(!previousInfiniteDeposits);
                spec.afterReload();
                CodecHelper.assertValueEqual(helper, maxRpm.get(), INNER_RPM, "nested config override");
                CodecHelper.assertValueEqual(helper, new TomlWriter().writeToString(config.getConfigData()),
                        backingBefore, "original nested config while overrides are active");
                helper.assertTrue(Arrays.equals(fileBefore, Files.readAllBytes(config.getFullPath())),
                        "Overriding a nested Create value must not save its config file");
            }
            CodecHelper.assertValueEqual(helper, maxRpm.get(), OUTER_RPM, "outer override after nested scope closes");
            CodecHelper.assertValueEqual(helper, ServerConfig.INFINITE_DEPOSITS.get(), previousInfiniteDeposits,
                    "second config restored after nested scope closes");
        }

        CodecHelper.assertValueEqual(helper, maxRpm.get(), previousRpm, "original Create config after scopes close");
        helper.assertTrue(Arrays.equals(fileBefore, Files.readAllBytes(config.getFullPath())),
                "Closing nested scopes must not save the config file");
        helper.succeed();
    }
}
