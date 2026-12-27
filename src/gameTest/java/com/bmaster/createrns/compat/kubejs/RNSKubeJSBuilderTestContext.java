package com.bmaster.createrns.compat.kubejs;

import com.bmaster.createrns.compat.kubejs.deposit.catalysts.CatalystsKubeEvent;
import com.bmaster.createrns.compat.kubejs.deposit.enable.EnableDepositsKubeEvent;
import com.bmaster.createrns.compat.kubejs.deposit.recipe.MiningRecipeKubeRecipe;
import com.bmaster.createrns.compat.kubejs.deposit.recipe.MiningRecipeKubeRecipeTestHelper;
import com.bmaster.createrns.compat.kubejs.deposit.structures.DepositStructuresKubeEvent;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupDiagnostics;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupDiagnostics.Diagnostic;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupDiagnostics.Severity;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupEventProcessor;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupEventProcessor.StartupEvents;
import com.bmaster.createrns.data.deposit.DepositResources;
import dev.latvian.mods.kubejs.client.LangKubeEvent;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.gametest.framework.GameTestHelper;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Supplier;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSKubeJSBuilderTestContext {
    private final RNSKubeJSBuilderTestHelper helper;
    private final CatalystsKubeEvent catalysts = new CatalystsKubeEvent();
    private final DepositStructuresKubeEvent depositStructures = new DepositStructuresKubeEvent();
    private final EnableDepositsKubeEvent structureSet =
            new EnableDepositsKubeEvent(depositStructures);
    private final List<Diagnostic> setupDiagnostics = new ArrayList<>();
    private final KubeStartupEventProcessor processor = new KubeStartupEventProcessor(() -> {
        // Tests configure builders before processing; replay that setup as the event supplier's diagnostics.
        setupDiagnostics.forEach(KubeStartupDiagnostics::add);
        return new StartupEvents(catalysts, depositStructures, structureSet);
    });

    public RNSKubeJSBuilderTestContext(GameTestHelper helper) {
        this.helper = new RNSKubeJSBuilderTestHelper(helper);
    }

    public RNSKubeJSBuilderTestHelper helper() {
        return helper;
    }

    public <T> T captureSetup(Supplier<T> action) {
        return KubeStartupDiagnostics.capture(setupDiagnostics, action);
    }

    public CatalystsKubeEvent catalysts() {
        return catalysts;
    }

    public DepositStructuresKubeEvent depositStructures() {
        return depositStructures;
    }

    public EnableDepositsKubeEvent structureSet() {
        return structureSet;
    }

    public KubeStartupEventProcessor processor() {
        return processor;
    }

    public DepositResources resources() {
        return processor.getProcessedEvents().resources();
    }

    public List<Diagnostic> validationErrors() {
        return processor.getProcessedEvents().diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == Severity.ERROR).toList();
    }

    public MiningRecipeKubeRecipe miningRecipe(String id) {
        return MiningRecipeKubeRecipeTestHelper.create(id);
    }

    public RNSKubeJSBuilderTestData assembleData() {
        var generator = new RNSKubeJSBuilderTestGenerator();
        processor.generateData(generator);
        return new RNSKubeJSBuilderTestData(generator.generatedById());
    }

    public LangKubeEvent assembleLang(String langId) {
        var event = new LangKubeEvent(langId, new LinkedHashMap<>());
        processor.generateLang(event);
        return event;
    }

    public LangKubeEvent assembleLang() {
        return assembleLang("en_us");
    }
}
