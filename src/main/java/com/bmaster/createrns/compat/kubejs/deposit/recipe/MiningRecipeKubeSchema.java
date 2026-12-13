package com.bmaster.createrns.compat.kubejs.deposit.recipe;

import com.bmaster.createrns.content.deposit.mining.recipe.WeightedResourceStack;
import com.mojang.datafixers.util.Either;
import dev.latvian.mods.kubejs.recipe.RecipeKey;
import dev.latvian.mods.kubejs.recipe.component.*;
import dev.latvian.mods.kubejs.recipe.schema.RecipeSchema;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MiningRecipeKubeSchema {
    static final String AIR_BLOCK_ID = "minecraft:air";
    static final String OVERWORLD_ID = "minecraft:overworld";
    static final String NETHER_ID = "minecraft:the_nether";
    static final String END_ID = "minecraft:the_end";
    static final int DEFAULT_WEIGHT = 1;
    static final int DEFAULT_COUNT = 1;

    private static final RecipeKey<Long> DURABILITY_CORE =
            NumberComponent.longRange(1, Long.MAX_VALUE).key("core");
    private static final RecipeKey<Long> DURABILITY_EDGE =
            NumberComponent.longRange(1, Long.MAX_VALUE).key("edge");
    private static final RecipeKey<Float> DURABILITY_RANDOM_SPREAD =
            NumberComponent.floatRange(0, 1).key("random_spread");
    static final RecipeComponentBuilder DURABILITY_COMPONENT =
            RecipeComponent.builder(DURABILITY_CORE, DURABILITY_EDGE, DURABILITY_RANDOM_SPREAD);

    // Scripted yields use one ID. Existing datapack recipes can also supply an ordered fallback list.
    private static final RecipeKey<Either<String, String[]>> WEIGHTED_ITEM_IDS =
            StringComponent.ANY.or(StringComponent.ANY.asArray()).key("item");
    private static final RecipeKey<Integer> WEIGHTED_ITEM_COUNT =
            NumberComponent.intRange(1, WeightedResourceStack.MAX_COUNT).key("count").optional(DEFAULT_COUNT);
    private static final RecipeKey<Boolean> WEIGHTED_ITEM_COMPAT =
            BooleanComponent.BOOLEAN.key("compat").optional(false);
    private static final RecipeKey<Integer> WEIGHTED_ITEM_WEIGHT =
            NumberComponent.intRange(1, Integer.MAX_VALUE).key("weight").optional(DEFAULT_WEIGHT);
    static final RecipeComponentBuilder WEIGHTED_ITEM_COMPONENT =
            RecipeComponent.builder(WEIGHTED_ITEM_IDS, WEIGHTED_ITEM_COUNT, WEIGHTED_ITEM_WEIGHT, WEIGHTED_ITEM_COMPAT);

    private static final RecipeKey<Either<String, String[]>> WEIGHTED_FLUID_IDS =
            StringComponent.ANY.or(StringComponent.ANY.asArray()).key("fluid");
    private static final RecipeKey<Integer> WEIGHTED_FLUID_AMOUNT =
            NumberComponent.intRange(1, Integer.MAX_VALUE).key("amount");
    private static final RecipeKey<Integer> WEIGHTED_FLUID_WEIGHT =
            NumberComponent.intRange(1, Integer.MAX_VALUE).key("weight").optional(DEFAULT_WEIGHT);
    private static final RecipeKey<Boolean> WEIGHTED_FLUID_COMPAT =
            BooleanComponent.BOOLEAN.key("compat").optional(false);
    static final RecipeComponentBuilder WEIGHTED_FLUID_COMPONENT =
            RecipeComponent.builder(WEIGHTED_FLUID_IDS, WEIGHTED_FLUID_AMOUNT, WEIGHTED_FLUID_WEIGHT, WEIGHTED_FLUID_COMPAT);

    static final ArrayRecipeComponent<String> CATALYSTS_COMPONENT = StringComponent.NON_EMPTY.asArray();
    static final ArrayRecipeComponent<Either<RecipeComponentBuilderMap, RecipeComponentBuilderMap>> YIELD_OPTIONS_COMPONENT =
            WEIGHTED_ITEM_COMPONENT.or(WEIGHTED_FLUID_COMPONENT).asArray();
    private static final RecipeKey<Float> YIELD_CHANCE =
            NumberComponent.floatRange(0, 1).key("chance").optional(1F);
    private static final RecipeKey<Either<RecipeComponentBuilderMap, RecipeComponentBuilderMap>[]> YIELD_OPTIONS =
            YIELD_OPTIONS_COMPONENT.key("options");
    private static final RecipeKey<String[]> YIELD_CATALYSTS =
            CATALYSTS_COMPONENT.key("catalysts").optional(new String[0]);
    private static final RecipeKey<Integer> YIELD_EMI_SLOT_COLOR =
            NumberComponent.INT.key("emi_slot_color").optional(0);
    static final RecipeComponentBuilder YIELD_COMPONENT =
            RecipeComponent.builder(YIELD_OPTIONS, YIELD_CHANCE, YIELD_CATALYSTS, YIELD_EMI_SLOT_COLOR);
    static final ArrayRecipeComponent<RecipeComponentBuilderMap> YIELDS_COMPONENT = YIELD_COMPONENT.asArray();

    static final RecipeKey<String> DEPOSIT_BLOCK = StringComponent.ID.key("deposit_block")
            .defaultOptional()
            .exclude()
            .noBuilders();
    static final RecipeKey<String> DIMENSION = StringComponent.ID.key("dimension")
            .optional(OVERWORLD_ID)
            .exclude()
            .noBuilders();
    static final RecipeKey<String> REPLACE_WHEN_DEPLETED = StringComponent.ID.key("replace_when_depleted")
            .optional(AIR_BLOCK_ID)
            .exclude()
            .noBuilders();
    static final RecipeKey<RecipeComponentBuilderMap> DURABILITY = DURABILITY_COMPONENT.key("durability")
            .defaultOptional()
            .exclude()
            .noBuilders();
    static final RecipeKey<RecipeComponentBuilderMap[]> YIELDS = YIELDS_COMPONENT.key("yields")
            .defaultOptional()
            .exclude()
            .noBuilders();

    public static RecipeSchema schema() {
        return new RecipeSchema(MiningRecipeKubeRecipe.class, MiningRecipeKubeRecipe::new,
                DEPOSIT_BLOCK, YIELDS, DIMENSION, REPLACE_WHEN_DEPLETED, DURABILITY)
                .constructor()
                .uniqueId(recipe -> {
                    var depositBlock = recipe.getValue(DEPOSIT_BLOCK);
                    var dimension = recipe.getValue(DIMENSION);
                    return RecipeSchema.normalizeId(normalizeForId(
                            depositBlock != null ? depositBlock : "missing_deposit_block")
                            + "_" + normalizeForId(dimension != null ? dimension : OVERWORLD_ID));
                });
    }

    static RecipeComponentBuilderMap durability(long core, long edge, float randomSpread) {
        var durability = new RecipeComponentBuilderMap(DURABILITY_COMPONENT);
        durability.put(DURABILITY_CORE, core);
        durability.put(DURABILITY_EDGE, edge);
        durability.put(DURABILITY_RANDOM_SPREAD, randomSpread);
        return durability;
    }

    static RecipeComponentBuilderMap weightedItem(String id, int count, int weight) {
        var item = new RecipeComponentBuilderMap(WEIGHTED_ITEM_COMPONENT);
        item.put(WEIGHTED_ITEM_IDS, Either.left(id));
        if (count != DEFAULT_COUNT) item.put(WEIGHTED_ITEM_COUNT, count);
        if (weight != DEFAULT_WEIGHT) item.put(WEIGHTED_ITEM_WEIGHT, weight);
        item.put(WEIGHTED_ITEM_COMPAT, false);
        return item;
    }

    static RecipeComponentBuilderMap weightedFluid(String id, int amount, int weight) {
        var fluid = new RecipeComponentBuilderMap(WEIGHTED_FLUID_COMPONENT);
        fluid.put(WEIGHTED_FLUID_IDS, Either.left(id));
        fluid.put(WEIGHTED_FLUID_AMOUNT, amount);
        if (weight != DEFAULT_WEIGHT) fluid.put(WEIGHTED_FLUID_WEIGHT, weight);
        fluid.put(WEIGHTED_FLUID_COMPAT, false);
        return fluid;
    }

    static RecipeComponentBuilderMap yield(
            float chance,
            Either<RecipeComponentBuilderMap, RecipeComponentBuilderMap>[] options,
            String[] catalysts,
            @Nullable Integer emiSlotColor
    ) {
        var yield = new RecipeComponentBuilderMap(YIELD_COMPONENT);
        if (chance != 1F)
            yield.put(YIELD_CHANCE, chance);
        yield.put(YIELD_OPTIONS, options);
        if (catalysts.length > 0)
            yield.put(YIELD_CATALYSTS, catalysts);
        if (emiSlotColor != null)
            yield.put(YIELD_EMI_SLOT_COLOR, emiSlotColor);
        return yield;
    }

    private static String normalizeForId(String value) {
        return value.replace(':', '_').replace('/', '_');
    }

    private MiningRecipeKubeSchema() {
    }
}
