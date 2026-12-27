package com.bmaster.createrns.compat.kubejs;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.compat.kubejs.deposit.block.DepositBlockKubeBuilder;
import com.bmaster.createrns.compat.kubejs.deposit.recipe.MiningRecipeKubeSchema;
import com.bmaster.createrns.compat.kubejs.util.KubeStartupEventProcessor;
import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.client.LangEventJS;
import dev.latvian.mods.kubejs.generator.DataJsonGenerator;
import dev.latvian.mods.kubejs.recipe.schema.RegisterRecipeSchemasEvent;
import dev.latvian.mods.kubejs.registry.RegistryInfo;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSKubeJSPlugin extends KubeJSPlugin {
    static {
        RNSKubeJSPluginBridge.install(() -> KubeStartupEventProcessor.INSTANCE.getProcessedEvents().selectedDepositBlocks());
    }

    @Override
    public void init() {
        RegistryInfo.BLOCK.addType(
                CreateRNS.asResource("deposit").toString(),
                DepositBlockKubeBuilder.class,
                DepositBlockKubeBuilder::new);
    }

    @Override
    public void registerEvents() {
        RNSStartupKubeEvents.init();
    }

    @Override
    public void registerRecipeSchemas(RegisterRecipeSchemasEvent event) {
        event.register(CreateRNS.asResource("mining"), MiningRecipeKubeSchema.schema());
    }

    @Override
    public void generateDataJsons(DataJsonGenerator generator) {
        KubeStartupEventProcessor.INSTANCE.generateData(generator);
    }

    @Override
    public void onServerReload() {
        // KubeJS 6 resets the server console after datapack generation. Capture diagnostics after that reset.
        KubeStartupEventProcessor.INSTANCE.reportDiagnostics();
    }

    @Override
    public void generateLang(LangEventJS event) {
        KubeStartupEventProcessor.INSTANCE.generateLang(event);
    }
}
