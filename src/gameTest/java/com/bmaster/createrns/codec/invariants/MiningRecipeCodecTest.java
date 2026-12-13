package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSDeposits;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipe;
import com.bmaster.createrns.util.CodecHelper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class MiningRecipeCodecTest {
    private static final TagKey<Item> PLANKS_TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.parse("minecraft:planks"));

    @GameTest(template = "empty16x16")
    public void parsesRecipeWithReplacementAndDurabilityDefaults(GameTestHelper helper) {
        var serializedRecipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(),
                CodecHelper.registries(helper), """
                        {
                          "deposit_block": "create_rns:iron_deposit_block",
                          "yields": [
                            {
                              "options": [
                                {
                                  "item": "minecraft:diamond",
                                  "weight": 1
                                }
                              ]
                            }
                          ]
                        }
                        """, "mining recipe");
        var recipe = serializedRecipe.toRecipe(CreateRNS.asResource("test_recipe"));

        CodecHelper.assertSame(helper, RNSDeposits.IRON_DEPOSIT.get(), recipe.getDepositBlock(), "deposit block");
        CodecHelper.assertSame(helper, Blocks.AIR, recipe.getReplacementBlock(), "replacement block");
        CodecHelper.assertValueEqual(helper, recipe.getDurability().core(), 0L, "durability core");
        CodecHelper.assertValueEqual(helper, recipe.getDurability().edge(), 0L, "durability edge");
        CodecHelper.assertFloat(helper, recipe.getDurability().randomSpread(), 0.0f, "durability spread");
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()),
                "Recipe initialization should succeed when all yields resolve");
        CodecHelper.assertSame(helper, Items.DIAMOND, recipe.getYields().get(0).options.get(0).resource().item().orElseThrow(),
                "resolved yield item");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void initializeSkipsCompatOptionsAndEmptyYields(GameTestHelper helper) {
        var serializedRecipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(),
                CodecHelper.registries(helper), """
                        {
                          "deposit_block": "create_rns:iron_deposit_block",
                          "yields": [
                            {
                              "options": [
                                {
                                  "item": "create_rns:definitely_missing_item",
                                  "compat": true,
                                  "weight": 1
                                }
                              ]
                            },
                            {
                              "options": [
                                {"fluid": "#create_rns_test:empty_yield_resource", "amount": 250, "compat": true}
                              ]
                            },
                            {
                              "options": [
                                {"item": "#create_rns_test:empty_yield_resource", "compat": true},
                                {"fluid": "#create_rns_test:missing_yield_resource", "amount": 250, "compat": true},
                                {
                                  "item": "#minecraft:planks",
                                  "weight": 2
                                }
                              ]
                            }
                          ]
                        }
                        """, "mixed-validity mining recipe");
        var recipe = serializedRecipe.toRecipe(CreateRNS.asResource("test_recipe"));

        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()),
                "Recipe initialization should keep any yields that resolve against live game data");
        CodecHelper.assertValueEqual(helper, recipe.getYields().size(), 1, "remaining initialized yield count");
        CodecHelper.assertValueEqual(helper, recipe.getYields().get(0).options.size(), 1, "Only the resolved option remains");
        var resolvedItem = recipe.getYields().get(0).options.get(0).resource().item().orElseThrow();
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), resolvedItem, PLANKS_TAG),
                "Tag-backed yields should resolve to an item from the live planks tag");
        helper.assertTrue(resolvedItem != Items.AIR, "Tag-backed yields should resolve to a non-air item");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void unresolvedRequiredOptionsInvalidateTheEntireRecipe(GameTestHelper helper) {
        for (var option : List.of(
                "{\"item\":\"#create_rns_test:missing_yield_resource\"%s}",
                "{\"item\":\"#create_rns_test:empty_yield_resource\"%s}",
                "{\"fluid\":\"#create_rns_test:missing_yield_resource\",\"amount\":250%s}",
                "{\"fluid\":\"#create_rns_test:empty_yield_resource\",\"amount\":250%s}")) {
            for (var compat : List.of("", ",\"compat\":false")) {
                var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(),
                        CodecHelper.registries(helper), """
                        {
                          "deposit_block": "create_rns:iron_deposit_block",
                          "yields": [
                            {"options": [{"fluid": "minecraft:water", "amount": 250}]},
                            {"options": [{"item": "minecraft:diamond"}, %s]},
                            {"options": [{"item": "minecraft:iron_ingot"}]}
                          ]
                        }
                        """.formatted(option.formatted(compat)), "recipe with unresolved required option").toRecipe(CreateRNS.asResource("test_fluid_yields"));

                helper.assertFalse(recipe.initialize(helper.getLevel().registryAccess()),
                        "One unresolved required option invalidates all yields: " + option.formatted(compat));
                helper.assertTrue(recipe.getYields().isEmpty(), "Valid sibling outputs cannot keep the recipe active");
                helper.assertFalse(recipe.initialize(helper.getLevel().registryAccess()),
                        "Repeated initialization cannot revive an invalid recipe");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void requiredOptionsCanResolveLaterFallbacks(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "create_rns:iron_deposit_block",
                  "yields": [{"options": [
                    {"item": ["#create_rns_test:missing_yield_resource", "#create_rns_test:empty_yield_resource",
                              "minecraft:diamond"], "compat": false},
                    {"fluid": ["#create_rns_test:missing_yield_resource", "#create_rns_test:empty_yield_resource",
                               "minecraft:water"], "amount": 250, "compat": false}
                  ]}]
                }
                """, "required options with fallback candidates").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        helper.assertTrue(recipe.initialize(helper.getLevel().registryAccess()),
                "An unresolved candidate does not invalidate an option with a usable fallback");
        var options = recipe.getYields().get(0).options;
        CodecHelper.assertValueEqual(helper, options.get(0).resource().item().orElseThrow(), Items.DIAMOND, "Item fallback resolves");
        CodecHelper.assertValueEqual(helper, options.get(options.size() - 1).resource().fluid().orElseThrow(), Fluids.WATER, "Fluid fallback resolves");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void missingCompatOptionsDoNotLeaveAnEmptyRecipeActive(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "create_rns:iron_deposit_block",
                  "yields": [
                    {"options": [{"item": "#create_rns_test:missing_yield_resource", "compat": true}]},
                    {"options": [{"fluid": "#create_rns_test:empty_yield_resource", "amount": 250, "compat": true}]}
                  ]
                }
                """, "recipe with only unresolved compat options").toRecipe(CreateRNS.asResource("test_fluid_yields"));
        helper.assertFalse(recipe.initialize(helper.getLevel().registryAccess()), "A recipe needs at least one output");
        helper.assertTrue(recipe.getYields().isEmpty(), "Empty compat yields are removed");
        helper.assertFalse(recipe.initialize(helper.getLevel().registryAccess()), "An empty recipe stays inactive");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void rejectsRecipeWithOutOfRangeDurability(GameTestHelper helper) {
        CodecHelper.assertFails(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "create_rns:iron_deposit_block",
                  "durability": {
                    "core": 0,
                    "edge": 4,
                    "random_spread": 0.25
                  },
                  "yields": [
                    {
                      "options": [
                        {
                          "item": "minecraft:diamond",
                          "weight": 1
                        }
                      ]
                    }
                  ]
                }
                """, "Value 0 outside of range [1:9223372036854775807]");
        helper.succeed();
    }

    private static boolean isInTag(RegistryAccess access, Item item, TagKey<Item> tag) {
        var values = access.lookupOrThrow(Registries.ITEM).get(tag).orElse(null);
        if (values == null) return false;
        return values.stream().anyMatch(holder -> holder.value() == item);
    }

    @GameTest(template = "empty16x16")
    public void parsesRecipeWithUntaggedDepositBlock(GameTestHelper helper) {
        var recipe = CodecHelper.assertParses(helper, MiningRecipe.CODEC.codec(), CodecHelper.registries(helper), """
                {
                  "deposit_block": "minecraft:stone",
                  "yields": [
                    {
                      "options": [
                        {
                          "item": "minecraft:diamond"
                        }
                      ]
                    }
                  ]
                }
                """, "mining recipe with untagged deposit block").toRecipe(CreateRNS.asResource("test_fluid_yields"));

        CodecHelper.assertSame(helper, Blocks.STONE, recipe.getDepositBlock(), "untagged deposit block");
        helper.succeed();
    }
}
