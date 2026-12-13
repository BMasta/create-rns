package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.LogCapture;
import com.bmaster.createrns.util.codec.ItemWithFallbacks;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import com.google.gson.JsonElement;
import com.mojang.math.MethodsReturnNonnullByDefault;
import com.mojang.serialization.Codec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class ItemWithFallbacksCodecTest {
    private static final TagKey<Item> PLANKS_TAG =
            TagKey.create(Registries.ITEM, ResourceLocation.parse("minecraft:planks"));

    @GameTest(template = "empty16x16")
    public void parsesSingleItemAndRoundTripsAsScalar(GameTestHelper helper) {
        var codec = ItemWithFallbacks.STRICT_CODEC;
        var parsed = CodecHelper.assertParses(helper, codec, CodecHelper.json(), "\"minecraft:diamond\"",
                "item fallback scalar");
        var diamond = ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("minecraft:diamond"));

        CodecHelper.assertSame(helper, Items.AIR, parsed.value(),
                "Direct-item fallback should stay unresolved until live registry resolution");
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false),
                "Direct-item fallback should resolve against live registry data");
        CodecHelper.assertSame(helper, diamond, parsed.value(), "resolved fallback item");
        assertRoundTrips(helper, codec, parsed, "\"minecraft:diamond\"", "scalar item fallback");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void parsesSingleTagAndRoundTripsAsSingletonList(GameTestHelper helper) {
        var codec = ItemWithFallbacks.STRICT_CODEC;
        var parsed = CodecHelper.assertParses(helper, codec, CodecHelper.json(), "[\"#minecraft:planks\"]",
                "item fallback singleton list");

        CodecHelper.assertSame(helper, Items.AIR, parsed.value(),
                "Tag-backed fallback should stay unresolved until live registry initialization");
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false),
                "Singleton-list tag fallback should initialize against live registry data");
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), parsed.value(), PLANKS_TAG),
                "Singleton-list tag fallback should resolve to an item from the live planks tag");
        helper.assertTrue(parsed.value() != Items.AIR,
                "Singleton-list tag fallback should not resolve to air");
        assertRoundTrips(helper, codec, parsed, "[\"#minecraft:planks\"]", "singleton-list item fallback");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void resolvesFallbackEntriesInListedOrder(GameTestHelper helper) {
        var codec = ItemWithFallbacks.STRICT_CODEC;
        var sourceJson = """
                [
                  "create_rns:definitely_missing_item",
                  "#minecraft:planks",
                  "minecraft:diamond"
                ]
                """;
        var parsed = CodecHelper.assertParses(helper, codec, CodecHelper.json(), sourceJson,
                "ordered item fallback list");

        CodecHelper.assertSame(helper, Items.AIR, parsed.value(),
                "Fallbacks that depend on tags should stay unresolved until initialization");
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false),
                "Ordered item fallback list should initialize against live registry data");
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), parsed.value(), PLANKS_TAG),
                "Fallback resolution should stop at the first entry that resolves");
        assertRoundTrips(helper, codec, parsed, sourceJson, "ordered item fallback list");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void strictResolvableCodecRejectsAllUnregisteredDirectCandidates(GameTestHelper helper) {
        CodecHelper.assertFails(helper, ItemWithFallbacks.STRICT_RESOLVABLE_CODEC, CodecHelper.json(), """
                [
                  "create_rns:first_missing_item",
                  "create_rns:second_missing_item"
                ]
                """, "None of the item resources or tags resolved: [create_rns:first_missing_item, create_rns:second_missing_item]");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void strictCodecDefersUnregisteredDirectCandidateResolution(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, ItemWithFallbacks.STRICT_CODEC, CodecHelper.json(),
                "\"create_rns:definitely_missing_item\"", "deferred item fallback");

        CodecHelper.assertSame(helper, Items.AIR, parsed.value(),
                "Unregistered strict fallback should remain unresolved until initialization");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void rejectsMalformedFallbacksWithoutPartialResults(GameTestHelper helper) {
        for (var codec : List.of(ItemWithFallbacks.STRICT_CODEC, ItemWithFallbacks.LENIENT_CODEC)) {
            for (var source : List.of("\"#\"", "[\"minecraft:stone\", \"#\"]")) {
                var result = CodecHelper.parse(codec, CodecHelper.json(), source);
                helper.assertTrue(result.error().isPresent(), "A tag without an id must fail decoding");
                helper.assertTrue(result.resultOrPartial(message -> {}).isEmpty(),
                        "Malformed fallbacks must not produce a partially decoded list");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void resolveFailsWhenNoFallbackCandidateResolves(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, ItemWithFallbacks.STRICT_CODEC, CodecHelper.json(), """
                        [
                          "create_rns:definitely_missing_item",
                          "#create_rns:definitely_missing_tag"
                        ]
                        """, "unresolvable item fallback list");

        try (var logs = LogCapture.capture(CreateRNS.LOGGER.getName())) {
            helper.assertFalse(parsed.resolve(helper.getLevel().registryAccess(), false),
                    "Unresolvable strict fallbacks should fail during live registry resolution");
            helper.assertTrue(logs.contains("Could not resolve item \"create_rns:definitely_missing_item\""),
                    "Unresolvable fallback errors should report missing direct item candidates");
            helper.assertTrue(logs.contains("Could not resolve item tag \"#create_rns:definitely_missing_tag\""),
                    "Unresolvable fallback errors should report missing tag candidates");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void strictResolutionRejectsAirButLenientResolutionAcceptsIt(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, ItemWithFallbacks.STRICT_CODEC, CodecHelper.json(), """
                ["create_rns:missing_item", "#create_rns:missing_item_tag", "minecraft:air"]
                """, "empty item fallback");
        try (var logs = LogCapture.capture(CreateRNS.LOGGER.getName())) {
            helper.assertFalse(parsed.resolve(helper.getLevel().registryAccess(), false),
                    "Strict resolution must reject air even though it is registered");
            helper.assertTrue(logs.contains("Could not resolve item \"create_rns:missing_item\""),
                    "Empty resolution should also report earlier missing item candidates");
            helper.assertTrue(logs.contains("Could not resolve item tag \"#create_rns:missing_item_tag\""),
                    "Empty resolution should also report earlier missing tag candidates");
            helper.assertTrue(logs.contains("Could not resolve item \"minecraft:air\""),
                    "Resolution should explain why air was rejected");
        }
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), true),
                "Lenient resolution should accept an empty item");
        CodecHelper.assertSame(helper, Items.AIR, parsed.value(), "lenient empty item");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void codecRoundTripsOriginalEntriesAndListShape(GameTestHelper helper) {
        var codec = ItemWithFallbacks.STRICT_CODEC;
        var parsed = CodecHelper.assertParses(helper, codec, CodecHelper.json(), """
                        [
                          "create_rns:definitely_missing_item",
                          "#minecraft:planks",
                          "minecraft:diamond"
                        ]
                        """, "codec round-trip item fallback");

        var restored = roundTrip(ItemWithFallbacks.LENIENT_CODEC, parsed);

        CodecHelper.assertSame(helper, Items.AIR, restored.value(),
                "Codec round-trip should preserve unresolved tag-backed fallbacks before initialization");
        helper.assertTrue(restored.resolve(helper.getLevel().registryAccess(), false),
                "Restored fallback should initialize against live registry data");
        helper.assertTrue(isInTag(helper.getLevel().registryAccess(), restored.value(), PLANKS_TAG),
                "Codec round-trip should preserve the resolved main item");
        assertRoundTrips(helper, codec, restored, """
                [
                  "create_rns:definitely_missing_item",
                  "#minecraft:planks",
                  "minecraft:diamond"
                ]
                """, "codec round-trip item fallback");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void stackSubstitutionAppliesOnlyToResolvedTags(GameTestHelper helper) {
        var direct = new SubstitutingItemFallback("minecraft:stone");
        helper.assertTrue(direct.resolve(helper.getLevel().registryAccess(), false), "Stone should resolve");
        CodecHelper.assertSame(helper, ForgeRegistries.ITEMS.getValue(ResourceLocation.parse("minecraft:stone")),
                direct.value(), "direct resource should remain unchanged");

        var tag = new SubstitutingItemFallback("#minecraft:planks");
        helper.assertTrue(tag.resolve(helper.getLevel().registryAccess(), false), "Planks tag should resolve");
        CodecHelper.assertSame(helper, Items.DIAMOND, tag.value(), "tag result should use the stack substitution");
        helper.succeed();
    }

    private static void assertRoundTrips(
            GameTestHelper helper, Codec<ItemWithFallbacks> codec,
            ItemWithFallbacks parsed, String sourceJson, String valueName
    ) {
        JsonElement encoded = codec.encodeStart(CodecHelper.json(), parsed).result().orElse(null);
        helper.assertTrue(encoded != null, "Expected " + valueName + " encode success");
        CodecHelper.assertValueEqual(helper, encoded, CodecHelper.parseJson(sourceJson), valueName + " JSON");
    }

    private static boolean isInTag(RegistryAccess access, Item item, TagKey<Item> tag) {
        var values = access.lookupOrThrow(Registries.ITEM).get(tag).orElse(null);
        if (values == null) return false;
        return values.stream().anyMatch(holder -> holder.value() == item);
    }

    private static <T> T roundTrip(Codec<T> codec, T value) {
        var encoded = codec.encodeStart(NbtOps.INSTANCE, value).result().orElseThrow();
        return codec.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
    }

    @ParametersAreNonnullByDefault
    @MethodsReturnNonnullByDefault
    private static class SubstitutingItemFallback extends ItemWithFallbacks {
        private SubstitutingItemFallback(String entry) {
            super(List.of(ResourceOrTagLocation.parse(entry)), false);
        }

        @Override
        protected Item resolveFromResourceStack(Item resource) {
            return Items.DIAMOND;
        }
    }
}
