package com.bmaster.createrns.compat.kubejs;

import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.annotation.ParametersAreNonnullByDefault;

/// Used for safely interacting with the plugin regardless of KubeJS availability
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSKubeJSPluginBridge {
    private static Supplier<Map<ResourceLocation, Set<ResourceLocation>>> selection = Map::of;

    public static Map<ResourceLocation, Set<ResourceLocation>> getSelectedDepositBlocks() {
        return selection.get();
    }

    static void install(Supplier<Map<ResourceLocation, Set<ResourceLocation>>> selection) {
        RNSKubeJSPluginBridge.selection = selection;
    }

    private RNSKubeJSPluginBridge() {
    }
}
