package com.bmaster.createrns.compat.kubejs.deposit.recipe;

import com.bmaster.createrns.compat.kubejs.util.KubeSourceLine;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import com.mojang.datafixers.util.Either;
import dev.latvian.mods.kubejs.recipe.component.CustomObjectRecipeComponent;
import dev.latvian.mods.kubejs.script.SourceLine;
import dev.latvian.mods.kubejs.typings.Info;
import dev.latvian.mods.kubejs.util.RegistryAccessContainer;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.util.HideFromJS;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class YieldKubeBuilder {
    private static final int DEFAULT_WEIGHT = 1;
    private static final int DEFAULT_COUNT = 1;
    private static final int RGB_STRING_LENGTH = 7;
    private static final long OPAQUE_ARGB_MASK = 0xFF000000L;

    private final List<Either<List<CustomObjectRecipeComponent.Value>, List<CustomObjectRecipeComponent.Value>>> options =
            new ArrayList<>();
    private final List<String> catalysts = new ArrayList<>();

    private SourceLine recipeErrorSourceLine = SourceLine.UNKNOWN;
    private float chance = 1;
    private int emiSlotColor = 0;

    @Info("Sets the chance for this yield to roll. Must be between 0 and 1.")
    public YieldKubeBuilder chance(Context cx, float chance) {
        var coarseSourceLine = SourceLine.of(cx);
        return chance(chance, KubeSourceLine.methodCall(coarseSourceLine, "chance"));
    }

    @HideFromJS
    public YieldKubeBuilder chance(float chance) {
        return chance(chance, SourceLine.UNKNOWN);
    }

    YieldKubeBuilder chance(float chance, SourceLine sourceLine) {
        if (recipeErrorSourceLine.isUnknown() && (chance < 0 || chance > 1)) recipeErrorSourceLine = sourceLine;

        this.chance = chance;
        return this;
    }

    @HideFromJS
    public YieldKubeBuilder item(String itemOrTagId) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, DEFAULT_WEIGHT, SourceLine.UNKNOWN);
    }

    @Info("Adds an item with the default weight of 1. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder item(Context cx, String itemOrTagId) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, DEFAULT_WEIGHT, SourceLine.of(cx));
    }

    @HideFromJS
    public YieldKubeBuilder item(String itemOrTagId, int weight) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, weight, SourceLine.UNKNOWN);
    }

    @Info("Adds an item with configurable weight. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder item(Context cx, String itemOrTagId, int weight) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, weight, SourceLine.of(cx));
    }

    @HideFromJS
    public YieldKubeBuilder itemStack(String itemOrTagId, int count) {
        return addItemStack(itemOrTagId, count, DEFAULT_WEIGHT, SourceLine.UNKNOWN);
    }

    @Info("Adds an item stack with the default weight of 1. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder itemStack(Context cx, String itemOrTagId, int count) {
        return addItemStack(itemOrTagId, count, DEFAULT_WEIGHT, SourceLine.of(cx));
    }

    @HideFromJS
    public YieldKubeBuilder itemStack(String itemOrTagId, int count, int weight) {
        return addItemStack(itemOrTagId, count, weight, SourceLine.UNKNOWN);
    }

    @Info("Adds an item stack with configurable weight. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder itemStack(Context cx, String itemOrTagId, int count, int weight) {
        return addItemStack(itemOrTagId, count, weight, SourceLine.of(cx));
    }

    @HideFromJS
    public YieldKubeBuilder fluidStack(String fluidId, int amount) {
        return addFluidStack(fluidId, amount, DEFAULT_WEIGHT, SourceLine.UNKNOWN);
    }

    @Info("Adds a fluid stack with the default weight of 1. Passing a fluid tag picks the first available fluid.")
    public YieldKubeBuilder fluidStack(Context cx, String fluidId, int amount) {
        return addFluidStack(fluidId, amount, DEFAULT_WEIGHT, SourceLine.of(cx));
    }

    @HideFromJS
    public YieldKubeBuilder fluidStack(String fluidId, int amount, int weight) {
        return addFluidStack(fluidId, amount, weight, SourceLine.UNKNOWN);
    }

    @Info("Adds a fluid stack with configurable weight. Passing a fluid tag picks the first available fluid.")
    public YieldKubeBuilder fluidStack(Context cx, String fluidId, int amount, int weight) {
        return addFluidStack(fluidId, amount, weight, SourceLine.of(cx));
    }

    @Info("Requires the specified catalyst requirement set for this yield.")
    public YieldKubeBuilder catalyst(Context cx, String catalyst) {
        var coarseSourceLine = SourceLine.of(cx);
        return catalyst(catalyst, KubeSourceLine.methodCall(coarseSourceLine, "catalyst"),
                RegistryAccessContainer.of(cx).access());
    }

    @HideFromJS
    public YieldKubeBuilder catalyst(String catalyst) {
        return catalyst(catalyst, SourceLine.UNKNOWN, RegistryAccess.EMPTY);
    }

    YieldKubeBuilder catalyst(String catalyst, SourceLine sourceLine, RegistryAccess registryAccess) {
        var parsed = ResourceLocation.tryParse(catalyst);
        var exists = parsed != null && catalystExists(registryAccess, parsed);
        if (recipeErrorSourceLine.isUnknown() && !exists) recipeErrorSourceLine = sourceLine;

        catalysts.add(parsed == null ? catalyst : parsed.toString());
        return this;
    }

    @Info("""
            Sets the background color shown for this yield in the mining recipe as a 32-bit ARGB integer.
            Only needed for the legacy mining recipe style used in EMI!
            """)
    public YieldKubeBuilder emiSlotColor(int emiSlotColor) {
        this.emiSlotColor = emiSlotColor;
        return this;
    }

    @Info("""
            Sets the background color shown for this yield in the mining recipe as a #rrggbb string.
            Only needed for the legacy mining recipe style used in EMI!
            """)
    public YieldKubeBuilder emiSlotColor(String emiSlotColor) {
        this.emiSlotColor = parseEmiSlotColor(emiSlotColor);
        return this;
    }

    boolean hasOptions() {
        return !options.isEmpty();
    }

    SourceLine recipeErrorSourceLine() {
        return recipeErrorSourceLine;
    }

    List<CustomObjectRecipeComponent.Value> build() {
        if (!hasOptions()) throw new IllegalStateException("Yield must define at least one item or fluid");

        var keys = MiningRecipeKubeSchema.YIELD_COMPONENT.keys();
        var yield = new ArrayList<CustomObjectRecipeComponent.Value>(keys.size());
        if (chance != 1) {
            yield.add(new CustomObjectRecipeComponent.Value(keys.getFirst(), 0, chance));
        }

        yield.add(new CustomObjectRecipeComponent.Value(keys.get(1), 1, List.copyOf(options)));

        if (!catalysts.isEmpty()) {
            yield.add(new CustomObjectRecipeComponent.Value(keys.get(2), 2, List.copyOf(catalysts)));
        }

        if (emiSlotColor != 0) {
            yield.add(new CustomObjectRecipeComponent.Value(keys.get(3), 3, emiSlotColor));
        }

        return List.copyOf(yield);
    }

    YieldKubeBuilder addItemStack(String itemOrTagId, int count, int weight, SourceLine sourceLine) {
        var parsed = ResourceOrTagLocation.tryParse(itemOrTagId);
        if (recipeErrorSourceLine.isUnknown() && (count < 1 || count > Item.ABSOLUTE_MAX_STACK_SIZE
                || weight <= 0 || parsed == null
                || (!parsed.isTag() && BuiltInRegistries.ITEM.get(parsed.id()) == Items.AIR))) {
            recipeErrorSourceLine = sourceLine;
        }

        var keys = MiningRecipeKubeSchema.WEIGHTED_ITEM_COMPONENT.keys();
        var item = new ArrayList<CustomObjectRecipeComponent.Value>(keys.size());
        var id = parsed == null ? itemOrTagId : parsed.encode();
        item.add(new CustomObjectRecipeComponent.Value(keys.getFirst(), 0, Either.left(id)));
        if (count != DEFAULT_COUNT) {
            item.add(new CustomObjectRecipeComponent.Value(keys.get(1), 1, count));
        }
        if (weight != DEFAULT_WEIGHT) {
            item.add(new CustomObjectRecipeComponent.Value(keys.get(2), 2, weight));
        }
        item.add(new CustomObjectRecipeComponent.Value(keys.get(3), 3, false));

        options.add(Either.left(List.copyOf(item)));
        return this;
    }

    private YieldKubeBuilder addFluidStack(String fluidId, int amount, int weight, SourceLine sourceLine) {
        var parsed = ResourceOrTagLocation.tryParse(fluidId);
        if (recipeErrorSourceLine.isUnknown() && (amount <= 0 || weight <= 0 || parsed == null
                || (!parsed.isTag() && BuiltInRegistries.FLUID.get(parsed.id()) == Fluids.EMPTY))) {
            recipeErrorSourceLine = sourceLine;
        }
        var keys = MiningRecipeKubeSchema.WEIGHTED_FLUID_COMPONENT.keys();
        options.add(Either.right(List.of(
                new CustomObjectRecipeComponent.Value(keys.get(0), 0, Either.left(parsed == null ? fluidId : parsed.encode())),
                new CustomObjectRecipeComponent.Value(keys.get(1), 1, amount),
                new CustomObjectRecipeComponent.Value(keys.get(2), 2, weight),
                new CustomObjectRecipeComponent.Value(keys.get(3), 3, false))));
        return this;
    }

    private static boolean catalystExists(RegistryAccess registryAccess, ResourceLocation id) {
        var registry = registryAccess.registry(CatalystRequirementSet.REGISTRY_KEY);
        //noinspection OptionalIsPresent
        if (registry.isEmpty()) return true;

        return registry.get().getHolder(ResourceKey.create(CatalystRequirementSet.REGISTRY_KEY, id)).isPresent();
    }

    private static int parseEmiSlotColor(String emiSlotColor) {
        if (emiSlotColor.length() != RGB_STRING_LENGTH || emiSlotColor.charAt(0) != '#')
            throw new IllegalArgumentException("EMI slot color must be in the form #rrggbb");

        var rgb = emiSlotColor.substring(1);
        for (var i = 0; i < rgb.length(); i++) {
            if (Character.digit(rgb.charAt(i), 16) >= 0) continue;

            throw new IllegalArgumentException("EMI slot color must be in the form #rrggbb");
        }

        return (int) (OPAQUE_ARGB_MASK | Long.parseLong(rgb, 16));
    }
}
