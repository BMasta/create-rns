package com.bmaster.createrns.compat.jei;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.data.deposit.DepositResources;
import com.bmaster.createrns.RNSRecipeTypes;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipeLookup;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;

@JeiPlugin
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSJEI implements IModPlugin {
    public static final ResourceLocation ID = CreateRNS.asResource("jei_plugin");

    private static Object2ObjectOpenHashMap<ResourceKey<Level>, MiningRecipeCategory> categories;

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration reg) {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            categories = new Object2ObjectOpenHashMap<>();
            return;
        }

        categories = MiningRecipeLookup.getAllRelevantDimensions(level).stream().collect(Collectors.toMap(
                d -> d,
                d -> {
                    var categoryRL = DepositResources.miningCategoryId(d.location());
                    return new MiningRecipeCategory(
                            reg.getJeiHelpers(),
                            RecipeType.create(categoryRL.getNamespace(), categoryRL.getPath(), MiningRecipe.class));
                },
                (o, n) -> o,
                Object2ObjectOpenHashMap::new
        ));

        for (var category : categories.values()) {
            reg.addRecipeCategories(category);
        }

    }

    @Override
    public void registerRecipes(IRecipeRegistration reg) {
        registerMiningRecipes(reg);
        registerCatalystInfoPages(reg);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration reg) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var crsReg = level.registryAccess().registryOrThrow(CatalystRequirementSet.REGISTRY_KEY);

        var catalysts = new LinkedHashSet<Item>();
        catalysts.add(RNSBlocks.MINER_BEARING.asItem());
        catalysts.add(RNSBlocks.MINE_HEAD.asItem());
        crsReg.holders().forEach(holder -> {
            if (!holder.isBound()) return;
            var crs = holder.value();
            catalysts.addAll(crs.representativeItems);
        });

        for (var category : categories.values()) {
            for (var catalyst : catalysts) {
                reg.addRecipeCatalyst(catalyst, category.getRecipeType());
            }
        }
    }

    private static void registerMiningRecipes(IRecipeRegistration reg) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        var recipes = level.getRecipeManager().getAllRecipesFor(RNSRecipeTypes.MINING_RECIPE_TYPE.get());
        for (var e : categories.object2ObjectEntrySet()) {
            var dim = e.getKey();
            var category = e.getValue();
            reg.addRecipes(category.getRecipeType(), recipes.stream()
                    .filter(r -> r.getDimension() == dim)
                    .filter(r -> r.initialize(level.registryAccess()))
                    .toList());
        }
    }

    private static void registerCatalystInfoPages(IRecipeRegistration reg) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        var crsRegistry = level.registryAccess().registryOrThrow(CatalystRequirementSet.REGISTRY_KEY);
        var crsList = crsRegistry.entrySet().stream()
                .map(e -> crsRegistry.getHolderOrThrow(e.getKey()))
                .sorted(Comparator.comparingInt(crs -> crs.value().displayPriority))
                .toList();
        for (var crs : crsList) {
            reg.addItemStackInfo(
                    crs.value().representativeItems.stream()
                            .distinct()
                            .map(ItemStack::new)
                            .toList(),
                    CatalystRequirementSet.getNameComponent(crs)
                            .append("\n")
                            .append(CatalystRequirementSet.getDescriptionComponent(crs))
                            .append("\n\n")
            );
        }
    }
}
