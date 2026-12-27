package com.bmaster.createrns.compat.kubejs;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupDiagnostics;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupDiagnostics.Severity;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupEventProcessor;
import dev.latvian.mods.kubejs.util.ConsoleJS;
import dev.latvian.mods.kubejs.script.ScriptType;
import com.bmaster.createrns.compat.kubejs.util.KubeSourceLine;
import dev.latvian.mods.kubejs.script.ConsoleLine;
import dev.latvian.mods.kubejs.util.LogType;
import dev.latvian.mods.rhino.Context;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class StartupEventProcessorGameTest {
    @GameTest(template = "empty16x16")
    public void builderEmissionScenarios(GameTestHelper helper) {
        RNSKubeJSBuilderTestRunner.runAll(helper, StartupEventProcessorGameTest.class);
    }

    @RNSKubeJSBuilderTest
    private static void eventErrorsAndWarningsShareTheSnapshot(RNSKubeJSBuilderTestContext context) {
        var source = new KubeSourceLine("event_diagnostics.js", 3);
        var error = new IllegalArgumentException("Event handler failure");
        var processor = new KubeStartupEventProcessor(() -> {
            KubeStartupDiagnostics.warn("Event warning", source);
            KubeStartupDiagnostics.eventHandler("rnsEnableDeposits").handle(context.structureSet(), null, error);
            return new KubeStartupEventProcessor.StartupEvents(
                    context.catalysts(), context.depositStructures(), context.structureSet());
        });
        var diagnostics = processor.getProcessedEvents().diagnostics();
        var helper = context.helper();
        helper.assertValueEqual(diagnostics.stream().map(KubeStartupDiagnostics.Diagnostic::severity).toList(),
                List.of(Severity.WARNING, Severity.ERROR), "Event diagnostics retain their severity and order");
        helper.assertValueEqual(diagnostics.get(0).source(), source, "Warning retains its source");
        helper.assertTrue(diagnostics.get(diagnostics.size() - 1).error() == error, "Event exception is preserved for reporting");
        helper.assertTrue(context.processor().getProcessedEvents().diagnostics().isEmpty(),
                "Independent processors do not share captured event diagnostics");
    }

    @RNSKubeJSBuilderTest
    private static void legacyWarningsAreReplayedToServerConsole(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var previousConsole = ConsoleJS.SERVER;
        var console = new ConsoleJS(ScriptType.SERVER, previousConsole.logger);
        console.setWriteToFile(false);
        console.setCapturingErrors(true);
        ConsoleJS.SERVER = console;
        try {
            var cx = Context.enter();
            var scope = cx.initStandardObjects();
            scope.put(cx, "event", scope, Context.javaToJS(cx, context.structureSet(), scope));
            var scriptName = "deprecated_deposits.js";
            cx.evaluateString(scope, """
                    var dimension = event.overworld();
                    dimension.deposit('create_rns:deposit_coal', true);
                    dimension.deposit('create_rns:deposit_iron');
                    dimension.deposit('create_rns:deposit_gold', 7);
                    dimension.deposit('create_rns:deposit_copper', 9, false);
                    dimension.deposit('create_rns:deposit_zinc', d => d.enableWorldgen());
                    """, scriptName, 1, null);
            var snapshot = context.processor().getProcessedEvents();
            helper.assertTrue(context.validationErrors().isEmpty(), "Deprecation does not invalidate valid selections");
            helper.assertValueEqual(snapshot.diagnostics().size(), 4, "One warning per legacy call, none for callbacks");
            helper.assertTrue(snapshot.diagnostics().stream().allMatch(diagnostic -> diagnostic.severity() == Severity.WARNING),
                    "Deprecations are retained as warnings");
            helper.assertTrue(console.warnings.isEmpty(), "Early processing retains warnings until the server reload hook");
            var replacements = List.of(
                    "deposit('create_rns:deposit_coal', d => d.enableWorldgen())",
                    "deposit('create_rns:deposit_iron', d => d.enableWorldgen())",
                    "deposit('create_rns:deposit_gold', d => d.enableWorldgen(7))",
                    "deposit('create_rns:deposit_copper', d => {})");

            for (int reload = 0; reload < 2; reload++) {
                context.assembleData();
                helper.assertTrue(console.warnings.isEmpty(), "Datapack generation defers warnings until server reload");
                context.processor().reportDiagnostics();
                var warnings = List.copyOf(console.warnings);
                helper.assertValueEqual(warnings.size(), 4, "Server warning menu is populated on each reload");
                helper.assertTrue(console.errors.isEmpty(), "Deprecations stay warnings");
                for (int i = 0; i < warnings.size(); i++) {
                    var warning = warnings.get(i);
                    helper.assertValueEqual(warning.type, LogType.WARN, "Warning severity");
                    helper.assertTrue(warning.message.contains(replacements.get(i)), "Equivalent callback suggestion");
                    helper.assertTrue(warning.sourceLines.contains(new ConsoleLine.SourceLine(scriptName, i + 2)),
                            "Warning retains the original deposit call's source");
                }
                console.warnings.clear();
            }
            helper.assertTrue(context.processor().getProcessedEvents() == snapshot, "Reload reuses the cached snapshot");
        } finally {
            ConsoleJS.SERVER = previousConsole;
        }
    }

    @RNSKubeJSBuilderTest
    private static void freshProcessorDoesNotEmitResources(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        helper.assertTrue(context.processor().getProcessedEvents().selectedDepositBlocks().isEmpty(),
                "No enable event selection retains built-in defaults");

        var generated = context.assembleData();
        helper.assertValueEqual(generated.size(), 0, "fresh processor resource count");
    }

    @RNSKubeJSBuilderTest
    private static void catalystBuilderEmitsCatalystAndAttachmentTag(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var catalystId = CreateRNS.asResource("test_kubejs_stone_boost");

        context.catalysts().create(catalystId.toString())
                .attachment("minecraft:stone", 2)
                .representativeItem("minecraft:stone")
                .displayPriority(123);

        var generated = context.assembleData();

        var catalystPath = ResourceLocation.fromNamespaceAndPath(catalystId.getNamespace(),
                "create_rns/catalyst/" + catalystId.getPath());
        helper.assertTrue(generated.hasJson(catalystPath), "Expected generated catalyst JSON");
        helper.assertTrue(generated.hasJson(CreateRNS.asResource("tags/blocks/miner_attachments")),
                "Expected generated miner attachment tag");

        var catalystJson = generated.jsonObject(catalystPath);
        helper.assertValueEqual(catalystJson.get("display_priority").getAsInt(), 123, "display priority");
        var requirements = catalystJson.getAsJsonArray("requirements");
        helper.assertValueEqual(requirements.size(), 1, "requirement count");
        helper.assertValueEqual(requirements.get(0).getAsJsonObject().get("attachment").getAsString(),
                "minecraft:stone", "attachment block id");

        var tagJson = generated.jsonObject(CreateRNS.asResource("tags/blocks/miner_attachments"));
        helper.assertFalse(tagJson.has("replace") && tagJson.get("replace").getAsBoolean(),
                "Attachment tag should append instead of replace");
        var values = tagJson.getAsJsonArray("values");
        helper.assertValueEqual(values.size(), 1, "attachment tag value count");
        helper.assertValueEqual(values.get(0).getAsString(), "minecraft:stone", "attachment tag block");
    }

    @RNSKubeJSBuilderTest
    private static void structureSetBuilderCanSeeCustomStructuresConfiguredLater(RNSKubeJSBuilderTestContext context) {
        var helper = context.helper();
        var structureId = CreateRNS.asResource("test_kubejs_custom_structure");

        context.structureSet().nether();
        var overworld = context.structureSet().overworld();
        context.depositStructures().create(structureId.toString())
                .block("minecraft:ancient_debris")
                .scannerIcon("minecraft:iron_ingot")
                .nbt("create_rns:ore_deposit_small", 1);
        overworld.deposit(structureId.toString(), 7, true);

        var generated = context.assembleData();
        helper.assertTrue(generated.hasJson(CreateRNS.asResource("worldgen/structure_set/deposits")),
                "Expected overworld structure-set JSON");
        helper.assertTrue(generated.hasJson(CreateRNS.asResource("worldgen/structure_set/nether_deposits")),
                "Explicitly empty Nether emits a structure set");
        helper.assertTrue(generated.hasJson(ResourceLocation.fromNamespaceAndPath(structureId.getNamespace(),
                "create_rns/deposit_spec/" + structureId.getPath())), "Expected custom deposit spec JSON");
        helper.assertTrue(generated.hasJson(CreateRNS.asResource("worldgen/structure/" + structureId.getPath())),
                "Expected custom deposit structure JSON");
        helper.assertTrue(generated.hasJson(CreateRNS.asResource(
                "worldgen/processor_list/replace_with_minecraft_ancient_debris")),
                "Expected custom processor-list JSON");

        var structureSetJson = generated.jsonObject(CreateRNS.asResource("worldgen/structure_set/deposits"));
        var structures = structureSetJson.getAsJsonArray("structures");
        helper.assertValueEqual(structures.size(), 1, "overworld structure-set entry count");
        helper.assertValueEqual(structures.get(0).getAsJsonObject().get("structure").getAsString(),
                structureId.toString(), "overworld selected structure id");

        var depositsTagJson = generated.jsonObject(CreateRNS.asResource("tags/worldgen/structure/deposits"));
        var values = depositsTagJson.getAsJsonArray("values");
        helper.assertValueEqual(values.size(), 1, "deposit structure tag entry count");
        helper.assertValueEqual(values.get(0).getAsString(), structureId.toString(), "deposit structure tag id");
    }
}
