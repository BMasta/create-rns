package com.bmaster.createrns.util;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigTracker;
import net.minecraftforge.fml.config.ModConfig;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Keeps test overrides out of Forge's autosaving file configs and their background reloads.
 * Use on the server thread, close nested scopes in reverse order, and isolate multi-tick overrides in their own batch.
 */
public final class TestConfigScope implements AutoCloseable {
    private static final Map<ForgeConfigSpec, CommentedConfig> ACTIVE_CONFIGS = new IdentityHashMap<>();

    public static TestConfigScope open(ForgeConfigSpec... specs) {
        var scope = new TestConfigScope();
        try {
            for (var spec : specs) {
                if (scope.overrides.stream().anyMatch(override -> override.spec() == spec)) {
                    throw new IllegalArgumentException("Duplicate config spec in test scope");
                }

                var previous = ACTIVE_CONFIGS.get(spec);
                boolean nested = previous != null;
                if (!nested) {
                    previous = ConfigTracker.INSTANCE.fileMap().values().stream()
                            .filter(config -> config.getSpec() == spec && config.getConfigData() != null)
                            .map(ModConfig::getConfigData)
                            .findFirst()
                            .orElseThrow(() -> new IllegalStateException("Test config must be registered and loaded"));
                }

                // A shallow copy would retain autosaving sub-configs, including Create's kinetics settings.
                var temporary = new TomlParser().parse(new TomlWriter().writeToString(previous));
                scope.overrides.add(new ConfigOverride(spec, previous, temporary, nested));
                ACTIVE_CONFIGS.put(spec, temporary);
                spec.setConfig(temporary);
            }
            return scope;
        } catch (RuntimeException | Error exception) {
            scope.close();
            throw exception;
        }
    }

    private final List<ConfigOverride> overrides = new ArrayList<>();

    @Override
    public void close() {
        for (var override : overrides) {
            if (ACTIVE_CONFIGS.get(override.spec()) != override.temporary()) {
                throw new IllegalStateException("Nested test config scopes must close in reverse order");
            }
        }
        for (int i = overrides.size() - 1; i >= 0; i--) {
            var override = overrides.get(i);
            override.spec().setConfig(override.previous());
            if (override.nested()) {
                ACTIVE_CONFIGS.put(override.spec(), override.previous());
            } else {
                ACTIVE_CONFIGS.remove(override.spec());
            }
        }
        overrides.clear();
    }

    private TestConfigScope() {
    }

    private record ConfigOverride(
            ForgeConfigSpec spec, CommentedConfig previous, CommentedConfig temporary, boolean nested
    ) {}
}
