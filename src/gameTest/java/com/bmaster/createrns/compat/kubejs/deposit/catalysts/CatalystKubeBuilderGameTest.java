package com.bmaster.createrns.compat.kubejs.deposit.catalysts;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.compat.kubejs.RNSKubeJSBuilderTest;
import com.bmaster.createrns.compat.kubejs.RNSKubeJSBuilderTestContext;
import com.bmaster.createrns.compat.kubejs.RNSKubeJSBuilderTestHelper;
import com.bmaster.createrns.compat.kubejs.RNSKubeJSBuilderTestRunner;
import com.bmaster.createrns.compat.kubejs.util.KubeSourceLine;
import com.bmaster.createrns.compat.kubejs.util.StartupDiagnosticsTestHelper;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystRequirement;
import com.bmaster.createrns.util.BlendMode;
import com.bmaster.createrns.util.CodecHelper;
import com.google.gson.JsonObject;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Wrapper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static com.bmaster.createrns.compat.kubejs.RNSKubeJSBuilderTestAssertions.*;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class CatalystKubeBuilderGameTest {
    @GameTest(template = "empty16x16")
    public void catalystBuilderScenarios(GameTestHelper helper) {
        RNSKubeJSBuilderTestRunner.runAll(helper, CatalystKubeBuilderGameTest.class);
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadTextureBlendModesWorkFromJavaScript(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var modes = List.of("default", "normal", "overlay");
        for (var mode : modes) {
            var builder = context.catalysts().create("create_rns:test_js_texture_" + mode).fluid("water", 1);
            var cx = Context.enter();
            var scope = cx.initStandardObjects();
            scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
            var modeArgument = mode.equals("default") ? "" : ", '" + mode + "'";
            var result = cx.evaluateString(scope,
                    "builder.mineHeadTexture('test:small', 'test:large', 'test:huge'" + modeArgument + ");",
                    "mine_head_textures.js", 1, null);
            helper.assertTrue(Wrapper.unwrapped(result) == builder, "Both texture overloads support chaining");
        }
        var generated = context.assembleData();
        for (var mode : modes) {
            var json = generated.jsonObject(catalystPath(CreateRNS.asResource("test_js_texture_" + mode)));
            var expected = mode.equals("overlay") ? BlendMode.OVERLAY : BlendMode.NORMAL;
            helper.assertValueEqual(json.getAsJsonObject("mine_head_texture").get("blend_mode").getAsString(),
                    expected.getSerializedName(), "Generated JSON retains the selected mode");
            var decoded = CatalystRequirementSet.CODEC.parse(CodecHelper.registries(helper.raw()), json).getOrThrow(false, helper.raw()::fail);
            helper.assertValueEqual(decoded.mineHeadTexture.orElseThrow().blendMode(), expected,
                    "The runtime catalyst receives the mode selected in JavaScript");
        }
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadTexturesRejectInvalidBlendModes(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_invalid_texture_blends").fluid("water", 1);
        for (var mode : List.of("", "multiply", "OVERLAY")) {
            assertFatalBuilderError(helper, builder, "Unknown mine head texture blend mode",
                    () -> builder.mineHeadTexture("test:small", "test:large", "test:huge", mode));
        }
        assertFatalBuilderError(helper, builder, "Unknown mine head texture blend mode",
                () -> builder.mineHeadTexture("test:small", "test:large", "test:huge", null));
        helper.assertValueEqual(context.assembleData().size(), 0, "Invalid blend modes emit no catalyst resources");
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadSizesWorkFromJavaScript(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_js_sizes");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        var result = cx.evaluateString(scope, """
                builder.mineHeadSize('small').mineHeadSize('large').mineHeadSize('huge');
                """, "mine_head_sizes.js", 1, null);
        helper.assertTrue(Wrapper.unwrapped(result) == builder, "Size setter supports chaining");
        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(builder.id()));
        helper.assertValueEqual(json.get("requirements"), CodecHelper.parseJson("""
                [{"type":"mine_head_size", "size":"small"},
                 {"type":"mine_head_size", "size":"large"},
                 {"type":"mine_head_size", "size":"huge"}]
                """), "All lowercase sizes generate independent requirements");
        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated size-only catalyst");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Size requirements do not add attachments");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/mine_head_materials")),
                "Size requirements do not add materials");
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadSizeRejectsInvalidNames(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_invalid_sizes");
        for (var size : List.of("", " ", "medium", "LARGE")) {
            assertFatalBuilderError(helper, builder, "Unknown mine head size", () -> builder.mineHeadSize(size));
        }
        assertFatalBuilderError(helper, builder, "Unknown mine head size", () -> builder.mineHeadSize(null));
        helper.assertValueEqual(context.assembleData().size(), 0, "Invalid size builder emits no resources");
    }

    @RNSKubeJSBuilderTest
    private static void invalidSizeReportsItsScriptLine(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_sourced_size").mineHeadSize("small");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        var errors = StartupDiagnosticsTestHelper.captureErrors(() -> cx.evaluateString(scope, """
                builder
                  .mineHeadSize('medium');
                """, "invalid_size.js", 1, null));
        helper.assertValueEqual(errors.size(), 1, "Invalid size reports one error");
        helper.assertValueEqual(errors.get(0).source(), new KubeSourceLine("invalid_size.js", 2),
                "Size error points to the failed JS method call");
        helper.assertFalse(builder.isValid(), "Invalid size invalidates the builder");
        helper.assertValueEqual(context.assembleData().size(), 0, "Previously accepted size does not leak an invalid catalyst");
    }

    @RNSKubeJSBuilderTest
    private static void fluidSelectorsWorkFromJavaScript(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_fluid_selectors");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        var result = cx.evaluateString(scope, """
                builder.fluid('water', 10)
                  .fluid(['water', 'lava'], 100)
                  .fluid('#create_rns_test:catalyst_fluids', 50);
                """, "fluid_selectors.js", 1, null);
        helper.assertTrue(Wrapper.unwrapped(result) == builder, "Fluid selectors support chaining");
        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(builder.id()));
        var requirements = json.getAsJsonArray("requirements");
        helper.assertValueEqual(requirements.size(), 3, "Each call adds an independent requirement");
        assertFluidRequirement(helper, requirements.get(0).getAsJsonObject(), "minecraft:water", 10);
        helper.assertValueEqual(requirements.get(1), CodecHelper.parseJson("""
                {"type":"fluid", "fluid":["minecraft:water", "minecraft:lava"], "amount":100}
                """), "Fluid list is retained");
        helper.assertValueEqual(requirements.get(2), CodecHelper.parseJson("""
                {"type":"fluid", "fluid":"#create_rns_test:catalyst_fluids", "amount":50}
                """), "Fluid tag is retained");
        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated fluid selectors");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Fluid selectors do not add block attachments");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/mine_head_materials")),
                "Fluid selectors do not add mine head materials");
    }

    @RNSKubeJSBuilderTest
    private static void fluidSelectorsRejectInvalidInputs(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_invalid_fluid_selectors");
        assertFatalBuilderError(helper, builder, "cannot be empty", () -> builder.fluid(List.of(), 1));
        assertFatalBuilderError(helper, builder, "must contain only strings", () -> builder.fluid(List.of("water", 1), 1));
        assertFatalBuilderError(helper, builder, "must be a fluid id", () -> builder.fluid(null, 1));
        assertFatalBuilderError(helper, builder, "Unknown fluid", () -> builder.fluid(List.of("water", "testmod:missing"), 1));
        assertFatalBuilderError(helper, builder, "must not be minecraft:empty", () -> builder.fluid(List.of("water", "empty"), 1));
        assertFatalBuilderError(helper, builder, "not inside a fluid id list",
                () -> builder.fluid(List.of("water", "#minecraft:lava"), 1));
        for (var tag : List.of("#", "#minecraft:", "#bad tag")) {
            assertFatalBuilderError(helper, builder, "Invalid fluid tag", () -> builder.fluid(tag, 1));
        }
        helper.assertValueEqual(context.assembleData().size(), 0, "Invalid fluid builder emits no resources");
    }

    @RNSKubeJSBuilderTest
    private static void blockTagsRemainSelectorsAndBecomeNestedTagMembers(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_tag_requirements");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        cx.evaluateString(scope, """
                builder.attachment('#minecraft:planks', 2)
                  .attachment('stone')
                  .mineHeadMaterial('#logs', 4)
                  .mineHeadMaterial('diamond_block');
                """, "material_tags.js", 1, null);
        context.catalysts().create("create_rns:test_duplicate_tag_requirements")
                .attachment("#minecraft:planks").mineHeadMaterial("#minecraft:logs");
        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(builder.id()));
        var requirements = json.getAsJsonArray("requirements");
        assertAttachmentRequirement(helper, requirements.get(0).getAsJsonObject(), "#minecraft:planks", 2);
        helper.assertValueEqual(requirements.get(2), CodecHelper.parseJson("""
                {"type": "mine_head_material", "material": "#minecraft:logs", "count": 4}
                """), "Material tag is retained instead of eagerly expanded");
        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated tag-backed requirements");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/miner_attachments")).get("values"),
                "Nested attachment tag is deduplicated", "#minecraft:planks", "minecraft:stone");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/mine_head_materials")).get("values"),
                "Nested material tag is deduplicated", "#minecraft:logs", "minecraft:diamond_block");
    }

    @RNSKubeJSBuilderTest
    private static void destinationTagSelectorsDoNotCreateSelfReferences(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_existing_tag_selectors")
                .attachment("#create_rns:miner_attachments")
                .mineHeadMaterial("#create_rns:mine_head_materials");
        var generated = context.assembleData();
        helper.assertTrue(generated.hasJson(catalystPath(builder.id())), "Existing tag selectors still generate a catalyst");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Attachment tag must not contain itself");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/mine_head_materials")),
                "Material tag must not contain itself");
    }

    @RNSKubeJSBuilderTest
    private static void tagsCanBeDefinedByLaterDatapacks(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        context.catalysts().create("create_rns:test_late_tags")
                .attachment("#testmod:future_attachments")
                .mineHeadMaterial("#testmod:future_materials");
        var generated = context.assembleData();
        helper.assertTrue(context.validationErrors().isEmpty(), "Tag contents cannot be validated before datapacks load");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/mine_head_materials")).get("values"),
                "Future tag stays a nested member", "#testmod:future_materials");
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadMaterialsGenerateRequirementsAndTheirOwnTag(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var id = CreateRNS.asResource("test_material_inputs");
        context.catalysts().create(id.toString())
                .mineHeadMaterial("diamond_block")
                .mineHeadMaterial(List.of("iron_block", "gold_block", "iron_block"), 5)
                .mineHeadMaterial(new Object[]{"oak_log"}, 2)
                .fluid("water", 1);
        context.catalysts().create("create_rns:test_material_inputs_second")
                .mineHeadMaterial(List.of("gold_block", "copper_block"));

        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(id));
        var requirements = json.getAsJsonArray("requirements");
        helper.assertValueEqual(requirements.size(), 4, "Independent requirements retain their order");
        helper.assertValueEqual(requirements.get(0), CodecHelper.parseJson("""
                {"type": "mine_head_material", "material": "minecraft:diamond_block"}
                """), "Single block and default count");
        helper.assertValueEqual(requirements.get(1), CodecHelper.parseJson("""
                {"type": "mine_head_material", "material": ["minecraft:iron_block", "minecraft:gold_block", "minecraft:iron_block"], "count": 5}
                """), "Alternative materials with a combined count");
        helper.assertValueEqual(requirements.get(2), CodecHelper.parseJson("""
                {"type": "mine_head_material", "material": "minecraft:oak_log", "count": 2}
                """), "Single-element arrays serialize as a single block");
        assertFluidRequirement(helper, requirements.get(3).getAsJsonObject(), "minecraft:water", 1);
        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated mine head catalyst");

        var tag = generated.jsonObject(CreateRNS.asResource("tags/blocks/mine_head_materials"));
        helper.assertFalse(tag.has("replace") && tag.get("replace").getAsBoolean(), "Material tag appends to defaults");
        assertArrayStrings(helper, tag.get("values"), "Sorted, deduplicated materials from both builders",
                "minecraft:copper_block", "minecraft:diamond_block", "minecraft:gold_block", "minecraft:iron_block", "minecraft:oak_log");
        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Mine head materials do not become contraption attachments");
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadMaterialMethodsWorkFromJavaScript(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_js_materials");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        var result = cx.evaluateString(scope, """
                builder.mineHeadMaterial('iron_block')
                  .mineHeadMaterial('diamond_block', 2)
                  .mineHeadMaterial(['gold_block', 'copper_block'])
                  .mineHeadMaterial(['iron_block', 'gold_block'], 5)
                  .attachment('stone');
                """, "mine_head_materials.js", 1, null);
        helper.assertTrue(Wrapper.unwrapped(result) == builder, "All JS overloads support chaining");
        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(builder.id()));
        helper.assertValueEqual(json.getAsJsonArray("requirements").size(), 5, "All JS requirements were emitted");
        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "mixed material and attachment requirements from JavaScript");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/miner_attachments")).get("values"),
                "Only attachment blocks enter the attachment tag", "minecraft:stone");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/mine_head_materials")).get("values"),
                "Only material blocks enter the material tag",
                "minecraft:copper_block", "minecraft:diamond_block", "minecraft:gold_block", "minecraft:iron_block");
    }

    @RNSKubeJSBuilderTest
    private static void mineHeadMaterialsRejectInvalidInputs(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_invalid_materials");
        for (int count : new int[]{0, -1}) {
            assertFatalBuilderError(helper, builder, "must be positive", () -> builder.mineHeadMaterial("iron_block", count));
        }
        assertFatalBuilderError(helper, builder, "cannot be blank", () -> builder.mineHeadMaterial(" "));
        for (var tag : List.of("#", "#minecraft:", "#bad tag")) {
            assertFatalBuilderError(helper, builder, "Invalid block tag", () -> builder.mineHeadMaterial(tag));
        }
        assertFatalBuilderError(helper, builder, "not inside a block id list",
                () -> builder.mineHeadMaterial(List.of("iron_block", "#forge:storage_blocks/iron")));
        assertFatalBuilderError(helper, builder, "cannot be empty", () -> builder.mineHeadMaterial(List.of()));
        assertFatalBuilderError(helper, builder, "must contain only strings", () -> builder.mineHeadMaterial(List.of("iron_block", 1)));
        assertFatalBuilderError(helper, builder, "must be a block id or list of block ids", () -> builder.mineHeadMaterial(1));
        assertFatalBuilderError(helper, builder, "must be a block id or list of block ids", () -> builder.mineHeadMaterial(null));
        assertFatalBuilderError(helper, builder, "Invalid id", () -> builder.mineHeadMaterial("bad id"));
        assertFatalBuilderError(helper, builder, "Unknown block", () -> builder.mineHeadMaterial("create_rns:missing_material"));
        assertFatalBuilderError(helper, builder, "cannot have block entities", () -> builder.mineHeadMaterial(List.of("iron_block", "chest")));
        helper.assertTrue(builder.mineHeadMaterialBlocks().isEmpty(), "Rejected inputs must not add partial material lists");
        helper.assertValueEqual(context.assembleData().size(), 0, "Invalid material-only builder emits no files or tags");
    }

    @RNSKubeJSBuilderTest
    private static void invalidMaterialBuilderDoesNotContributeTagEntries(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create("create_rns:test_rejected_material_source").mineHeadMaterial("gold_block");
        var cx = Context.enter();
        var scope = cx.initStandardObjects();
        scope.put(cx, "builder", scope, Context.javaToJS(cx, builder, scope));
        var errors = StartupDiagnosticsTestHelper.captureErrors(() -> cx.evaluateString(scope, """
                builder
                  .mineHeadMaterial('iron_block', 0);
                """, "invalid_material.js", 1, null));
        helper.assertValueEqual(errors.size(), 1, "One sourced material error");
        helper.assertValueEqual(errors.get(0).source(), new KubeSourceLine("invalid_material.js", 2), "Error points to JS call");
        helper.assertFalse(builder.isValid(), "Bad material call invalidates the builder");
        context.catalysts().create("create_rns:test_valid_material_source").mineHeadMaterial("diamond_block");
        var generated = context.assembleData();
        helper.assertFalse(generated.hasJson(catalystPath(builder.id())), "Invalid builder emits no catalyst");
        assertArrayStrings(helper, generated.jsonObject(CreateRNS.asResource("tags/blocks/mine_head_materials")).get("values"),
                "Invalid builder's earlier materials are excluded", "minecraft:diamond_block");
    }

    @RNSKubeJSBuilderTest
    private static void fluidOnlyCatalystsOmitOptionalFieldsAndAttachmentTag(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var catalystId = CreateRNS.asResource("test_fluid_only");

        context.catalysts().create(catalystId.toString())
                .fluid("lava", 1000);

        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(catalystId));
        var lang = context.assembleLang();

        helper.assertFalse(json.has("chance_multiplier"), "Default chance multiplier should stay omitted");
        helper.assertFalse(json.has("count_multiplier"), "Default count multiplier should stay omitted");
        helper.assertFalse(json.has("optional"), "Optional flag should stay omitted by default");
        helper.assertFalse(json.has("display_priority"), "Display priority should stay omitted by default");
        helper.assertFalse(json.has("representative_items"), "Representative items should stay omitted by default");
        helper.assertFalse(json.has("hide_if_present"), "Hide-if-present should stay omitted by default");
        helper.assertFalse(json.has("play_when_active"), "Play-when-active should stay omitted by default");

        var requirements = json.getAsJsonArray("requirements");
        helper.assertValueEqual(requirements.size(), 1, "requirement count");
        assertFluidRequirement(helper, requirements.get(0).getAsJsonObject(), "minecraft:lava", 1000);

        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated fluid-only catalyst");

        helper.assertFalse(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Fluid-only catalysts should not emit the miner attachment tag");
        helper.assertTrue(lang.map.isEmpty(), "Expected no lang entries without displayName()/description()");
    }

    @RNSKubeJSBuilderTest
    private static void metadataLangAndRequirementOrderingSerializeCorrectly(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var catalystId = CreateRNS.asResource("nested/test_catalyst");

        context.catalysts().create(catalystId.toString())
                .displayName("Nested Catalyst")
                .description("Nested description")
                .chanceMultiplier(0f)
                .countMultiplier(2.5)
                .optional()
                .displayPriority(4)
                .displayPriority(9)
                .representativeItem("stone")
                .representativeItem("minecraft:diamond")
                .hideIfPresent("create_rns:overclock")
                .hideIfPresent("create_rns:resonance")
                .playWhenActive("create_rns:mining")
                .mineHeadTexture("create_rns:block/mine_head_overclocked", "create_rns:block/mine_head_large_overclocked",
                        "create_rns:block/mine_head_huge_overclocked")
                .attachment("stone")
                .fluid("lava", 250);

        var generated = context.assembleData();
        var json = generated.jsonObject(catalystPath(catalystId));
        var lang = context.assembleLang();

        CodecHelper.assertFloat(helper.raw(), json.get("chance_multiplier").getAsFloat(), 0f, "chance multiplier");
        helper.assertValueEqual(json.get("count_multiplier").getAsDouble(), 2.5, "count multiplier");
        helper.assertTrue(json.get("optional").getAsBoolean(), "Expected explicit optional flag");
        helper.assertValueEqual(json.get("display_priority").getAsInt(), 9, "last display priority wins");
        assertArrayStrings(helper, json.get("representative_items"), "representative items",
                "minecraft:stone",
                "minecraft:diamond");
        assertArrayStrings(helper, json.get("hide_if_present"), "hide-if-present entries",
                "create_rns:overclock",
                "create_rns:resonance");
        helper.assertValueEqual(json.getAsJsonObject("play_when_active").get("sound_id").getAsString(),
                "create_rns:mining", "play-when-active sound id");

        var textures = json.getAsJsonObject("mine_head_texture");
        helper.assertValueEqual(textures.get("small").getAsString(), "create_rns:block/mine_head_overclocked", "small texture");
        helper.assertValueEqual(textures.get("large").getAsString(), "create_rns:block/mine_head_large_overclocked", "large texture");
        helper.assertValueEqual(textures.get("huge").getAsString(), "create_rns:block/mine_head_huge_overclocked", "huge texture");

        var requirements = json.getAsJsonArray("requirements");
        helper.assertValueEqual(requirements.size(), 2, "requirement count");
        assertAttachmentRequirement(helper, requirements.get(0).getAsJsonObject(), "minecraft:stone", null);
        assertFluidRequirement(helper, requirements.get(1).getAsJsonObject(), "minecraft:lava", 250);

        CodecHelper.assertParses(helper.raw(), CatalystRequirementSet.CODEC, CodecHelper.registries(helper.raw()),
                json.toString(), "generated catalyst with metadata and mixed requirements");

        assertLangValue(helper, lang, "create_rns", "en_us",
                "create_rns.catalyst.nested.test_catalyst.name", "Nested Catalyst");
        assertLangValue(helper, lang, "create_rns", "en_us",
                "create_rns.catalyst.nested.test_catalyst.description", "Nested description");
    }

    @RNSKubeJSBuilderTest
    private static void attachmentInputsMergeIntoSortedDedupedTagValues(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var firstId = CreateRNS.asResource("test_attachment_inputs");
        var secondId = CreateRNS.asResource("test_attachment_inputs_second");

        context.catalysts().create(firstId.toString())
                .attachment(List.of("stone", "cobblestone"), 2)
                .attachment(new Object[]{"andesite"}, 3)
                .fluid("water", 1);
        context.catalysts().create(secondId.toString())
                .attachment(List.of("granite", "stone"))
                .attachment("diorite");

        var generated = context.assembleData();
        var firstJson = generated.jsonObject(catalystPath(firstId));
        var secondJson = generated.jsonObject(catalystPath(secondId));
        var firstRequirements = firstJson.getAsJsonArray("requirements");
        var secondRequirements = secondJson.getAsJsonArray("requirements");

        helper.assertValueEqual(firstRequirements.size(), 3, "first catalyst requirement count");
        assertAttachmentRequirement(helper, firstRequirements.get(0).getAsJsonObject(),
                List.of("minecraft:stone", "minecraft:cobblestone"), 2);
        assertAttachmentRequirement(helper, firstRequirements.get(1).getAsJsonObject(), "minecraft:andesite", 3);
        assertFluidRequirement(helper, firstRequirements.get(2).getAsJsonObject(), "minecraft:water", 1);

        helper.assertValueEqual(secondRequirements.size(), 2, "second catalyst requirement count");
        assertAttachmentRequirement(helper, secondRequirements.get(0).getAsJsonObject(),
                List.of("minecraft:granite", "minecraft:stone"), null);
        assertAttachmentRequirement(helper, secondRequirements.get(1).getAsJsonObject(), "minecraft:diorite", null);

        var tagJson = generated.jsonObject(CreateRNS.asResource("tags/blocks/miner_attachments"));
        helper.assertFalse(tagJson.has("replace") && tagJson.get("replace").getAsBoolean(),
                "Attachment tag should append instead of replace");
        assertArrayStrings(helper, tagJson.get("values"), "attachment tag values",
                "minecraft:andesite",
                "minecraft:cobblestone",
                "minecraft:diorite",
                "minecraft:granite",
                "minecraft:stone");
    }

    @RNSKubeJSBuilderTest
    private static void assemblyRejectsCatalystsWithoutRequirements(RNSKubeJSBuilderTestContext context) {
        context.catalysts().create(CreateRNS.asResource("test_missing_requirements").toString())
                .displayName("Missing Requirements");

        assertValidationError(context, "must define at least one requirement");
        context.helper().assertValueEqual(context.assembleData().size(), 0, "Invalid catalysts emit no data");
    }

    @RNSKubeJSBuilderTest
    private static void hideIfPresentResolvesForwardReferencesAndPermitsExternalDatapacks(
            RNSKubeJSBuilderTestContext context
    ) {
        context.catalysts().create("testmod:test_forward_reference")
                .hideIfPresent("testmod:test_later_catalyst")
                .hideIfPresent("create_rns:overclock")
                .hideIfPresent("external_datapack:unknown_to_kubejs")
                .fluid("water", 1);
        context.catalysts().create("testmod:test_later_catalyst").fluid("water", 1);
        context.helper().assertTrue(context.validationErrors().isEmpty(),
                "Forward references and external datapack catalysts are accepted");
        context.helper().assertValueEqual(context.assembleData().size(), 2, "Both valid catalysts generate");
    }

    @RNSKubeJSBuilderTest
    private static void unknownOwnedCatalystReferenceInvalidatesOnlyItsBuilder(RNSKubeJSBuilderTestContext context) {
        var invalid = context.catalysts().create("create_rns:test_bad_reference")
                .hideIfPresent("create_rns:unknown_catalyst")
                .fluid("water", 1);
        var valid = context.catalysts().create("create_rns:test_good_reference").fluid("water", 1);
        assertValidationError(context, "Unknown catalyst in hideIfPresent");
        context.helper().assertFalse(invalid.isValid(), "Unknown owned reference invalidates its builder");
        context.helper().assertTrue(valid.isValid(), "Unrelated builder remains valid");
        context.helper().assertValueEqual(context.assembleData().size(), 1, "Only valid catalyst generates");
    }

    @RNSKubeJSBuilderTest
    private static void catalystNamespaceOwnershipIncludesLaterDeclarations(RNSKubeJSBuilderTestContext context) {
        var invalid = context.catalysts().create("create_rns:test_later_namespace")
                .hideIfPresent("testmod:missing")
                .fluid("water", 1);
        context.catalysts().create("testmod:declared_later").fluid("water", 1);

        assertValidationError(context, "Unknown catalyst in hideIfPresent: testmod:missing");
        context.helper().assertFalse(invalid.isValid(), "A later declaration makes its namespace owned");
        context.helper().assertValueEqual(context.assembleData().size(), 1, "Valid later declaration still generates");
    }

    @RNSKubeJSBuilderTest
    private static void chanceMultiplierRejectsNegativeValues(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create(CreateRNS.asResource("test_invalid_chance").toString());

        assertFatalBuilderError(helper, builder, "must be non-negative",
                () -> builder.chanceMultiplier(-0.01f));
    }

    @RNSKubeJSBuilderTest
    private static void idBasedHelpersRejectBlankAndInvalidInputs(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create(CreateRNS.asResource("test_invalid_ids").toString());

        assertFatalBuilderError(helper, builder, "Id cannot be blank",
                () -> builder.representativeItem(" "));
        assertFatalBuilderError(helper, builder, "Id cannot be blank",
                () -> builder.playWhenActive(" "));
        assertFatalBuilderError(helper, builder, "Id cannot be blank",
                () -> builder.fluid(" ", 1));
        assertFatalBuilderError(helper, builder, "Catalyst id cannot be blank",
                () -> builder.hideIfPresent(" "));
        assertFatalBuilderError(helper, builder, "Invalid catalyst id: create_rns:bad id",
                () -> builder.hideIfPresent("create_rns:bad id"));
    }

    @RNSKubeJSBuilderTest
    private static void attachmentInputsRejectUnsupportedValues(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create(CreateRNS.asResource("test_invalid_attachments").toString());

        assertFatalBuilderError(helper, builder, "must be positive",
                () -> builder.attachment("stone", 0));
        assertFatalBuilderError(helper, builder, "must be positive",
                () -> builder.attachment("stone", -1));
        assertFatalBuilderError(helper, builder, "cannot be blank",
                () -> builder.attachment(" "));
        for (var tag : List.of("#", "#minecraft:", "#bad tag")) {
            assertFatalBuilderError(helper, builder, "Invalid block tag", () -> builder.attachment(tag));
        }
        assertFatalBuilderError(helper, builder, "not inside a block id list",
                () -> builder.attachment(List.of("stone", "#forge:stones")));
        assertFatalBuilderError(helper, builder, "cannot be empty",
                () -> builder.attachment(List.of()));
        assertFatalBuilderError(helper, builder, "must contain only strings",
                () -> builder.attachment(List.of("stone", Integer.valueOf(1))));
        helper.assertTrue(builder.attachmentBlocks().isEmpty(), "A rejected list must not add any attachment blocks");
        assertFatalBuilderError(helper, builder, "must be a block id or list of block ids",
                () -> builder.attachment(Integer.valueOf(1)));
    }

    @RNSKubeJSBuilderTest
    private static void fluidRejectsNonPositiveAmounts(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var builder = context.catalysts().create(CreateRNS.asResource("test_invalid_fluid_amount").toString());

        assertFatalBuilderError(helper, builder, "must be positive",
                () -> builder.fluid("lava", 0));
        assertFatalBuilderError(helper, builder, "must be positive",
                () -> builder.fluid("lava", -1));
    }

    private static void assertAttachmentRequirement(
            RNSKubeJSBuilderTestHelper helper, JsonObject requirement, String expectedBlockId, Integer expectedCount
    ) {
        helper.assertValueEqual(requirement.get("type").getAsString(), "attachment", "attachment requirement type");
        helper.assertValueEqual(requirement.get("attachment").getAsString(), expectedBlockId, "attachment requirement");
        assertAttachmentCount(helper, requirement, expectedCount);
    }

    private static void assertAttachmentRequirement(
            RNSKubeJSBuilderTestHelper helper, JsonObject requirement, List<String> expectedBlockIds, Integer expectedCount
    ) {
        helper.assertValueEqual(requirement.get("type").getAsString(), "attachment", "attachment requirement type");
        assertArrayStrings(helper, requirement.get("attachment"), "attachment requirement candidates",
                expectedBlockIds.toArray(String[]::new));
        assertAttachmentCount(helper, requirement, expectedCount);
    }

    private static void assertAttachmentCount(
            RNSKubeJSBuilderTestHelper helper, JsonObject requirement, Integer expectedCount
    ) {
        helper.assertValueEqual(requirement.has("count"), expectedCount != null, "attachment count presence");
        if (expectedCount != null) {
            helper.assertValueEqual(requirement.get("count").getAsInt(), expectedCount, "attachment count");
        }
    }

    private static void assertFluidRequirement(
            RNSKubeJSBuilderTestHelper helper, JsonObject requirement, String expectedFluidId, int expectedAmount
    ) {
        helper.assertValueEqual(requirement.get("type").getAsString(), "fluid", "fluid requirement type");
        helper.assertValueEqual(requirement.get("fluid").getAsString(), expectedFluidId, "fluid id");
        helper.assertValueEqual(requirement.get("amount").getAsInt(), expectedAmount, "fluid amount");

        var decoded = CodecHelper.assertParses(helper.raw(), FluidCatalystRequirement.CODEC,
                CodecHelper.registries(helper.raw()), requirement.toString(), "generated fluid requirement");
        helper.assertValueEqual(ForgeRegistries.FLUIDS.getKey(decoded.fluids.get(0).value()),
                ResourceLocation.parse(expectedFluidId), "decoded fluid id");
        helper.assertValueEqual(decoded.amount, expectedAmount, "decoded fluid amount");
    }

    private static ResourceLocation catalystPath(ResourceLocation catalystId) {
        return ResourceLocation.fromNamespaceAndPath(catalystId.getNamespace(),
                "create_rns/catalyst/" + catalystId.getPath());
    }
}
