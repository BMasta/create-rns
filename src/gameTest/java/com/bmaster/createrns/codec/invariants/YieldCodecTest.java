package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.Yield;
import com.bmaster.createrns.content.deposit.mining.recipe.WeightedResourceStack;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.LogCapture;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Collections;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class YieldCodecTest {
    private static final TagKey<Item> PLANKS_TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.parse("minecraft:planks"));

    @GameTest(template = "empty16x16")
    public void weightedItemParsesAndInitializesFromItemCandidate(GameTestHelper helper) {
        var weightedItem = CodecHelper.assertParses(helper, WeightedResourceStack.CODEC,
                CodecHelper.json(), """
                        {
                          "item": "minecraft:diamond",
                          "weight": 5
                        }
                        """, "weighted item");

        CodecHelper.assertValueEqual(helper, weightedItem.weight, 5, "weighted item weight");
        CodecHelper.assertSame(helper, Items.AIR, weightedItem.resource().item().orElseThrow(),
                "Direct weighted items should stay unresolved until initialization");
        helper.assertTrue(weightedItem.initialize(helper.getLevel().registryAccess()),
                "Direct weighted items should initialize against live registry data");
        CodecHelper.assertSame(helper, Items.DIAMOND, weightedItem.resource().item().orElseThrow(), "resolved weighted item");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void scaledCountRoundsUpOnlyWithinTolerance(GameTestHelper helper) {
        var entry = CodecHelper.assertParses(helper, WeightedResourceStack.CODEC, CodecHelper.json(),
                """
                {"item": "minecraft:diamond", "count": 2}
                """, "two-item yield");
        CodecHelper.assertValueEqual(helper, entry.scaledQuantity(2.4945), 4, "4.989 is outside the tolerance");
        CodecHelper.assertValueEqual(helper, entry.scaledQuantity(2.495), 5, "4.99 is exactly at the threshold");
        CodecHelper.assertValueEqual(helper, entry.scaledQuantity(2.4975), 5, "4.995 is inside the tolerance");
        CodecHelper.assertValueEqual(helper, entry.scaledQuantity(0.495), 1, "0.99 produces one item");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void weightedItemRejectsUnregisteredStrictDirectItemDuringDecoding(GameTestHelper helper) {
        CodecHelper.assertFails(helper, WeightedResourceStack.CODEC, CodecHelper.json(), """
                {
                  "item": "create_rns:definitely_missing_item",
                  "weight": 1
                }
                """, "None of the item resources or tags resolved: [create_rns:definitely_missing_item]");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void weightedItemInitializesFromLiveItemTags(GameTestHelper helper) {
        var weightedItem = CodecHelper.assertParses(helper, WeightedResourceStack.CODEC,
                CodecHelper.json(), """
                        {
                          "item": "#minecraft:planks",
                          "weight": 2
                        }
                        """, "tag-backed weighted item");

        CodecHelper.assertSame(helper, Items.AIR, weightedItem.resource().item().orElseThrow(),
                "Tag-backed weighted items should stay unresolved until initialization");
        helper.assertTrue(weightedItem.initialize(helper.getLevel().registryAccess()),
                "Tag-backed weighted items should initialize against live registry data");
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), weightedItem.resource().item().orElseThrow(), PLANKS_TAG),
                "Resolved weighted item should come from the live planks tag");
        helper.assertTrue(weightedItem.resource().item().orElseThrow() != Items.AIR,
                "Resolved weighted item from a live tag should not fall back to air");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void compatWeightedItemAllowsMissingCandidates(GameTestHelper helper) {
        var weightedItem = CodecHelper.assertParses(helper, WeightedResourceStack.CODEC,
                CodecHelper.json(), """
                        {
                          "item": "create_rns:definitely_missing_item",
                          "compat": true,
                          "weight": 1
                        }
                        """, "compat weighted item");

        helper.assertTrue(weightedItem.compat, "Compat weighted item should preserve the compat flag");
        CodecHelper.assertSame(helper, Items.AIR, weightedItem.resource().item().orElseThrow(),
                "Compat weighted item should fall back to air when unresolved");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void yieldParsesWithDefaultsAndInitializesItems(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                        {
                          "options": [
                            {
                              "item": "minecraft:diamond",
                              "count": 99,
                              "weight": 2
                            }
                          ],
                          "catalysts": ["create_rns:overclock"]
                        }
                        """, "yield");

        CodecHelper.assertFloat(helper, yield.chance, 1.0f, "yield chance");
        CodecHelper.assertValueEqual(helper, yield.options.size(), 1, "yield weighted item count");
        CodecHelper.assertValueEqual(helper, yield.getCRSIds().size(), 1, "yield catalyst count");
        CodecHelper.assertValueEqual(helper, yield.getCRSIds().get(0), CreateRNS.asResource("overclock"), "yield catalyst id");
        CodecHelper.assertValueEqual(helper, yield.emiSlotColor, 0, "yield slot color");

        var networkData = Yield.STREAM_CODEC.encodeStart(NbtOps.INSTANCE, yield).result().orElseThrow();
        var restored = Yield.STREAM_CODEC.parse(NbtOps.INSTANCE, networkData).result().orElseThrow();
        CodecHelper.assertValueEqual(helper, restored.options.get(0).quantity, 99, "stream codec stack count");
        var encoded = Yield.CODEC.encodeStart(CodecHelper.registries(helper), yield).result().orElseThrow();
        var entry = encoded.getAsJsonObject().getAsJsonArray("options").get(0).getAsJsonObject();
        CodecHelper.assertValueEqual(helper, entry.get("count").getAsInt(), 99, "encoded count is independent of weight");
        CodecHelper.assertValueEqual(helper, restored.getCRSIds(), yield.getCRSIds(),
                "stream codec catalyst ids");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()),
                "Yield initialization should succeed when referenced catalysts exist in the live registry");
        CodecHelper.assertSame(helper, Items.DIAMOND, yield.options.get(0).resource().item().orElseThrow(),
                "initialized yield item");
        CodecHelper.assertValueEqual(helper, yield.roll(helper.getLevel().random, new CatalystEffects(1f, 1d))
                        .orElseThrow().item().orElseThrow().getCount(), 99,
                "rolled stack count");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void explicitYieldChanceSurvivesCodecRoundTrip(GameTestHelper helper) {
        var ops = CodecHelper.registries(helper);
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, ops, """
                {"chance": 0.25, "options": [{"item": "minecraft:diamond"}]}
                """, "yield with explicit chance");
        CodecHelper.assertFloat(helper, yield.chance, 0.25f, "decoded yield chance");
        var json = Yield.CODEC.encodeStart(ops, yield).result().orElseThrow().getAsJsonObject();
        helper.assertTrue(json.has("chance"), "Encoding should preserve the chance field");
        CodecHelper.assertFloat(helper, json.get("chance").getAsFloat(), 0.25f, "encoded yield chance");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void zeroChanceYieldProducesNoOutput(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {"chance": 0, "options": [{"item": "minecraft:diamond"}]}
                """, "zero-chance yield");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()), "Diamond yield should initialize");
        helper.assertTrue(yield.roll(RandomSource.create(0), new CatalystEffects(1f, 1d)).isEmpty(),
                "Zero chance returns an empty optional");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void largeWeightsPreserveTheirCombinedTotal(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {"options": [{"item": "stone", "weight": 1500000000}, {"item": "diamond", "weight": 1500000000}]}
                """, "yield with a total weight above the integer limit");
        CodecHelper.assertValueEqual(helper, yield.getTotalWeight(), 3_000_000_000L, "Sum of valid item weights");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void guaranteedRollAtUpperBoundaryReturnsLastItem(GameTestHelper helper) {
        // Twelve equal float weights sum to slightly less than the largest possible chance roll.
        var firstEntries = Collections.nCopies(11, "{\"item\":\"stone\"}");
        var json = "{\"options\":[" + String.join(",", firstEntries) + ",{\"item\":\"diamond\",\"count\":3}]}";
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), json, "equal weights");
        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()), "Weighted items should resolve");
        var random = new LegacyRandomSource(0L) {
            @Override
            public float nextFloat() {
                return Math.nextDown(1f);
            }
        };
        var stack = yield.roll(random, new CatalystEffects(1f, 2d)).orElseThrow().item().orElseThrow();
        helper.assertTrue(stack.is(Items.DIAMOND), "The final item covers the rounding gap");
        CodecHelper.assertValueEqual(helper, stack.getCount(), 6, "The fallback item receives the count multiplier");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void yieldRetainsResolvableWeightedItemsWhenOthersFail(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.json(), """
                        {
                          "options": [
                            {
                              "item": "create_rns:definitely_missing_item",
                              "compat": true,
                              "weight": 1
                            },
                            {
                              "item": "#minecraft:planks",
                              "weight": 3
                            }
                          ]
                        }
                        """, "partially resolvable yield");

        helper.assertTrue(yield.initialize(helper.getLevel().registryAccess()),
                "Yield initialization should keep any weighted items that resolve");
        CodecHelper.assertValueEqual(helper, yield.options.size(), 1, "remaining weighted item count");
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), yield.options.get(0).resource().item().orElseThrow(), PLANKS_TAG),
                "Remaining weighted item should come from the live planks tag");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void yieldRejectsUnknownCatalystDuringInitialization(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.json(), """
                        {
                          "options": [
                            {
                              "item": "minecraft:diamond",
                              "weight": 1
                            }
                          ],
                          "catalysts": ["create_rns:missing_catalyst"]
                        }
                        """, "yield with missing catalyst");

        try (var logs = LogCapture.capture(CreateRNS.LOGGER.getName())) {
            helper.assertFalse(yield.initialize(helper.getLevel().registryAccess()),
                    "Yield initialization should fail when a referenced catalyst is missing");
            helper.assertTrue(logs.contains("Failed to get element create_rns:missing_catalyst"),
                    "Missing catalysts should retain the registry codec error message");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void yieldOmitsExplicitlyEmptyCatalysts(GameTestHelper helper) {
        var yield = CodecHelper.assertParses(helper, Yield.CODEC, CodecHelper.registries(helper), """
                {
                  "options": [
                    {
                      "item": "minecraft:diamond"
                    }
                  ],
                  "catalysts": []
                }
                """, "yield with empty catalysts");

        var encoded = Yield.CODEC.encodeStart(CodecHelper.registries(helper), yield).result().orElse(null);
        helper.assertTrue(encoded != null, "Yield with empty catalysts should encode");
        helper.assertFalse(encoded.getAsJsonObject().has("catalysts"),
                "Empty catalyst list should be omitted during encoding");
        try {
            yield.getCRSes().clear();
            helper.fail("Decoded catalyst list should be immutable");
        } catch (UnsupportedOperationException ignored) {
        }

        var networkData = Yield.STREAM_CODEC.encodeStart(NbtOps.INSTANCE, yield).result().orElseThrow();
        var restored = Yield.STREAM_CODEC.parse(NbtOps.INSTANCE, networkData).result().orElseThrow();
        helper.assertTrue(restored.getCRSes().isEmpty(), "Stream codec should preserve an empty catalyst list");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void yieldRejectsInvalidWeightedItemDefinition(GameTestHelper helper) {
        CodecHelper.assertFails(helper, Yield.CODEC, CodecHelper.json(), """
                        {
                          "options": [
                            {
                              "item": [],
                              "weight": 1
                            }
                          ]
                        }
                        """, "No item resources or tags specified");
        helper.succeed();
    }

    private static boolean isInTag(RegistryAccess access, Item item, TagKey<Item> tag) {
        var values = access.lookupOrThrow(Registries.ITEM).get(tag).orElse(null);
        if (values == null) return false;
        return values.stream().anyMatch(holder -> holder.value() == item);
    }
}
