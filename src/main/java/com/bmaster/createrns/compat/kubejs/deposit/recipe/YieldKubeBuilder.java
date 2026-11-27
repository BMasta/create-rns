package com.bmaster.createrns.compat.kubejs.deposit.recipe;

import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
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

    private final List<RecipeComponentBuilderMap> items = new ArrayList<>();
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

    boolean hasItems() {
        return !items.isEmpty();
    }

    RecipeComponentBuilderMap build() {
        if (items.isEmpty()) throw new IllegalStateException("Yield must define at least one item");

        return MiningRecipeKubeSchema.yield(
                chance,
                items.toArray(RecipeComponentBuilderMap[]::new),
                catalysts.toArray(String[]::new),
                emiSlotColor != 0 ? emiSlotColor : null
        );
    }

    private YieldKubeBuilder addItemStack(String itemOrTagId, int count, int weight) {
        var parsed = ResourceOrTagLocation.tryParse(itemOrTagId);
        var id = parsed == null ? itemOrTagId : parsed.encode();
        items.add(MiningRecipeKubeSchema.weightedItem(id, count, weight));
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
