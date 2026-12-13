package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.LogCapture;
import com.bmaster.createrns.util.codec.FluidWithFallbacks;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class FluidWithFallbacksCodecTest {
    @GameTest(template = "empty16x16")
    public void preservesScalarAndSingletonListShape(GameTestHelper helper) {
        for (var source : List.of("\"minecraft:lava\"", "[\"minecraft:lava\"]")) {
            var parsed = CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_CODEC, CodecHelper.json(),
                    source, "fluid fallback");
            CodecHelper.assertSame(helper, Fluids.EMPTY, parsed.value(), "unresolved fluid");
            helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false), "Lava should resolve");
            CodecHelper.assertSame(helper, ForgeRegistries.FLUIDS.getValue(ResourceLocation.parse("minecraft:lava")),
                    parsed.value(), "resolved fluid");
            CodecHelper.assertValueEqual(helper,
                    FluidWithFallbacks.STRICT_CODEC.encodeStart(CodecHelper.json(), parsed).result().orElseThrow(),
                    CodecHelper.parseJson(source), "original JSON shape");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void resolvesFirstAvailableFallbackIncludingTags(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_CODEC, CodecHelper.json(), """
                ["create_rns:missing_fluid", "#create_rns:missing_fluid_tag", "#minecraft:water", "minecraft:lava"]
                """, "ordered fluid fallbacks");
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false), "Water tag should resolve");
        var water = helper.getLevel().registryAccess().lookupOrThrow(Registries.FLUID)
                .get(TagKey.create(Registries.FLUID, ResourceLocation.parse("minecraft:water"))).orElseThrow();
        helper.assertTrue(water.stream().anyMatch(holder -> holder.value() == parsed.value()),
                "Resolution should stop at the water tag before reaching lava");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void validatesStrictAndLenientFallbacks(GameTestHelper helper) {
        CodecHelper.assertFails(helper, FluidWithFallbacks.STRICT_CODEC, CodecHelper.json(), "[]",
                "No fluid resources or tags specified");
        CodecHelper.assertFails(helper, FluidWithFallbacks.STRICT_RESOLVABLE_CODEC, CodecHelper.json(),
                "\"minecraft:empty\"", "None of the fluid resources or tags resolved: [minecraft:empty]");
        CodecHelper.assertFails(helper, FluidWithFallbacks.STRICT_RESOLVABLE_CODEC, CodecHelper.json(),
                "\"create_rns:missing_fluid\"",
                "None of the fluid resources or tags resolved: [create_rns:missing_fluid]");
        CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_RESOLVABLE_CODEC, CodecHelper.json(),
                "[\"create_rns:missing_fluid\", \"minecraft:lava\"]", "registered fallback");
        CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_RESOLVABLE_CODEC, CodecHelper.json(),
                "\"#create_rns:missing_fluid_tag\"", "deferred tag validation");

        for (var source : List.of("[]", "\"create_rns:missing_fluid\"")) {
            var parsed = CodecHelper.assertParses(helper, FluidWithFallbacks.LENIENT_CODEC, CodecHelper.json(),
                    source, "lenient fluid fallback");
            helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), true),
                    "Lenient resolution should allow missing fluid resources or tags");
            CodecHelper.assertSame(helper, Fluids.EMPTY, parsed.value(), "lenient empty fallback");
            CodecHelper.assertValueEqual(helper,
                    FluidWithFallbacks.LENIENT_CODEC.encodeStart(CodecHelper.json(), parsed).result().orElseThrow(),
                    CodecHelper.parseJson(source), "lenient JSON shape");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void rejectsMalformedFallbacksWithoutPartialResults(GameTestHelper helper) {
        for (var codec : List.of(FluidWithFallbacks.STRICT_CODEC, FluidWithFallbacks.LENIENT_CODEC)) {
            for (var source : List.of("\"#\"", "[\"minecraft:lava\", \"#\"]")) {
                var result = CodecHelper.parse(codec, CodecHelper.json(), source);
                helper.assertTrue(result.error().isPresent(), "A tag without an id must fail decoding");
                helper.assertTrue(result.resultOrPartial(message -> {}).isEmpty(),
                        "Malformed fallbacks must not produce a partially decoded list");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void reportsFluidSpecificResolutionFailures(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_CODEC, CodecHelper.json(), """
                ["create_rns:missing_fluid", "#create_rns:missing_fluid_tag"]
                """, "missing fluid fallbacks");
        try (var logs = LogCapture.capture(CreateRNS.LOGGER.getName())) {
            helper.assertFalse(parsed.resolve(helper.getLevel().registryAccess(), false),
                    "Strict resolution should fail without a matching resource");
            helper.assertTrue(logs.contains("Could not resolve fluid \"create_rns:missing_fluid\""),
                    "Missing resource should be identified as a fluid");
            helper.assertTrue(logs.contains("Could not resolve fluid tag \"#create_rns:missing_fluid_tag\""),
                    "Missing tag should be identified as a fluid tag");
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void strictResolutionRejectsEmptyFluidButLenientResolutionAcceptsIt(GameTestHelper helper) {
        var parsed = CodecHelper.assertParses(helper, FluidWithFallbacks.STRICT_CODEC, CodecHelper.json(), """
                ["create_rns:missing_fluid", "#create_rns:missing_fluid_tag", "minecraft:empty"]
                """, "empty fluid fallback");
        try (var logs = LogCapture.capture(CreateRNS.LOGGER.getName())) {
            helper.assertFalse(parsed.resolve(helper.getLevel().registryAccess(), false),
                    "Strict resolution must reject the empty fluid even though it is registered");
            helper.assertTrue(logs.contains("Could not resolve fluid \"create_rns:missing_fluid\""),
                    "Empty resolution should also report earlier missing fluid candidates");
            helper.assertTrue(logs.contains("Could not resolve fluid tag \"#create_rns:missing_fluid_tag\""),
                    "Empty resolution should also report earlier missing tag candidates");
            helper.assertTrue(logs.contains("Could not resolve fluid \"minecraft:empty\""),
                    "Resolution should explain why the empty fluid was rejected");
        }
        helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), true),
                "Lenient resolution should accept an empty fluid");
        CodecHelper.assertSame(helper, Fluids.EMPTY, parsed.value(), "lenient empty fluid");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void codecRoundTripsOriginalEntriesAndListShape(GameTestHelper helper) {
        for (var source : List.of("\"minecraft:lava\"", "[\"minecraft:lava\"]",
                "[\"create_rns:missing_fluid\", \"#minecraft:water\", \"minecraft:lava\"]")) {
            var codec = FluidWithFallbacks.STRICT_CODEC;
            var parsed = CodecHelper.assertParses(helper, codec, CodecHelper.json(), source, "fluid fallback");
            helper.assertTrue(parsed.resolve(helper.getLevel().registryAccess(), false), "Fluid should resolve");

            var encoded = codec.encodeStart(NbtOps.INSTANCE, parsed).result().orElseThrow();
            var restored = codec.parse(NbtOps.INSTANCE, encoded).result().orElseThrow();
            CodecHelper.assertSame(helper, Fluids.EMPTY, restored.value(),
                    "NBT decoding should defer fluid resolution");
            helper.assertTrue(restored.resolve(helper.getLevel().registryAccess(), false),
                    "Restored fluid should resolve");
            CodecHelper.assertSame(helper, parsed.value(), restored.value(), "restored resolved fluid");
            CodecHelper.assertValueEqual(helper,
                    codec.encodeStart(CodecHelper.json(), restored).result().orElseThrow(),
                    CodecHelper.parseJson(source), "restored JSON fallbacks");
        }
        helper.succeed();
    }
}
