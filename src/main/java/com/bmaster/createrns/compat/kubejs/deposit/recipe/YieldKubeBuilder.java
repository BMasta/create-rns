package com.bmaster.createrns.compat.kubejs.deposit.recipe;

import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import com.mojang.datafixers.util.Either;
import dev.latvian.mods.kubejs.recipe.component.RecipeComponentBuilderMap;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;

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

    private final List<Either<RecipeComponentBuilderMap, RecipeComponentBuilderMap>> options = new ArrayList<>();
    private final List<String> catalysts = new ArrayList<>();

    private float chance = 1;
    private int emiSlotColor = 0;

    @Info("Sets the chance for this yield to roll. Must be between 0 and 1.")
    public YieldKubeBuilder chance(float chance) {
        this.chance = chance;
        return this;
    }

    @Info("Adds an item with the default weight of 1. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder item(String itemOrTagId) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, DEFAULT_WEIGHT);
    }

    @Info("Adds an item with configurable weight. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder item(String itemOrTagId, int weight) {
        return addItemStack(itemOrTagId, DEFAULT_COUNT, weight);
    }

    @Info("Adds an item stack with the default weight of 1. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder itemStack(String itemOrTagId, int count) {
        return addItemStack(itemOrTagId, count, DEFAULT_WEIGHT);
    }

    @Info("Adds an item stack with configurable weight. Passing an item tag will pick the first available item.")
    public YieldKubeBuilder itemStack(String itemOrTagId, int count, int weight) {
        return addItemStack(itemOrTagId, count, weight);
    }

    @Info("Adds a fluid stack with the default weight of 1. Passing a fluid tag picks the first available fluid.")
    public YieldKubeBuilder fluidStack(String fluidId, int amount) {
        return addFluidStack(fluidId, amount, DEFAULT_WEIGHT);
    }

    @Info("Adds a fluid stack with configurable weight. Passing a fluid tag picks the first available fluid.")
    public YieldKubeBuilder fluidStack(String fluidId, int amount, int weight) {
        return addFluidStack(fluidId, amount, weight);
    }

    @Info("Requires the specified catalyst requirement set for this yield.")
    public YieldKubeBuilder catalyst(String catalyst) {
        var parsed = ResourceLocation.tryParse(catalyst);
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

    @SuppressWarnings("unchecked")
    RecipeComponentBuilderMap build() {
        if (!hasOptions()) throw new IllegalStateException("Yield must define at least one item or fluid");

        return MiningRecipeKubeSchema.yield(
                chance,
                options.toArray(Either[]::new),
                catalysts.toArray(String[]::new),
                emiSlotColor != 0 ? emiSlotColor : null
        );
    }

    private YieldKubeBuilder addItemStack(String itemOrTagId, int count, int weight) {
        var parsed = ResourceOrTagLocation.tryParse(itemOrTagId);
        var id = parsed == null ? itemOrTagId : parsed.encode();
        options.add(Either.left(MiningRecipeKubeSchema.weightedItem(id, count, weight)));
        return this;
    }

    private YieldKubeBuilder addFluidStack(String fluidId, int amount, int weight) {
        var parsed = ResourceOrTagLocation.tryParse(fluidId);
        var id = parsed == null ? fluidId : parsed.encode();
        options.add(Either.right(MiningRecipeKubeSchema.weightedFluid(id, amount, weight)));
        return this;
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
