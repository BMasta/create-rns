package com.bmaster.createrns;

import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSRecipeTypes {

    public static final RegistryEntry<RecipeSerializer<MiningRecipe>> MINING_SERIALIZER =
            CreateRNS.REGISTRATE.simple("mining", ForgeRegistries.Keys.RECIPE_SERIALIZERS,
                    () -> MiningRecipe.Serializer.INSTANCE);

    public static final RegistryEntry<RecipeType<MiningRecipe>> MINING_RECIPE_TYPE =
            CreateRNS.REGISTRATE.simple("mining", ForgeRegistries.Keys.RECIPE_TYPES, () -> new RecipeType<>() {
                @Override
                public String toString() {
                    return CreateRNS.ID + ":mining";
                }
            });

    @SuppressWarnings("EmptyMethod")
    public static void register() {
    }
}
