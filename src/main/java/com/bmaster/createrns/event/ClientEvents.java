package com.bmaster.createrns.event;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSItems;
import com.bmaster.createrns.RNSMisc;
import com.bmaster.createrns.RNSParticleTypes;
import com.bmaster.createrns.compat.Mods;
import com.bmaster.createrns.compat.map.journey.RNSJourneyMap;
import com.bmaster.createrns.compat.ponder.RNSPonderPlugin;
import com.bmaster.createrns.content.deposit.claiming.DepositClaimerInstanceHolder;
import com.bmaster.createrns.content.deposit.claiming.DepositClaimerOutlineRenderer;
import com.bmaster.createrns.content.deposit.info.FoundDepositClientCache;
import com.bmaster.createrns.content.deposit.info.sync.FoundDepositsSnapshotC2SPayload;
import com.bmaster.createrns.content.deposit.mining.MinerEffectsGenerator;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadModels;
import com.bmaster.createrns.content.deposit.mining.recipe.MiningRecipeLookup;
import com.bmaster.createrns.content.deposit.operating.DepositDetectionOutlineRenderer;
import com.bmaster.createrns.content.deposit.scanning.DepositScannerClientHandler;
import com.bmaster.createrns.infrastructure.ServerConfig;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Supplier;

@EventBusSubscriber(modid = CreateRNS.ID, value = Dist.CLIENT)
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class ClientEvents {
    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(RNSMisc.RNS_CLIENT_COMMAND);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Pre event) {
        DepositScannerClientHandler.tick();
        DepositClaimerOutlineRenderer.tick();
        DepositDetectionOutlineRenderer.tick();
        MinerEffectsGenerator.globalTick();
    }

    @SubscribeEvent
    public static void onClientInit(final FMLClientSetupEvent event) {
        RNSPonderPlugin.register();
    }

    @SubscribeEvent
    public static void onClientLogin(ClientPlayerNetworkEvent.LoggingIn e) {
        DepositDetectionOutlineRenderer.reset();
        if (ServerConfig.SHOW_FOUND_DEPOSITS_ON_MAP.get()) {
            PacketDistributor.sendToServer(FoundDepositsSnapshotC2SPayload.INSTANCE);
        }
    }

    @SubscribeEvent
    public static void onClientPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        DepositClaimerOutlineRenderer.clearOutline();
        DepositScannerClientHandler.clearState();
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FoundDepositClientCache.clear();
        DepositScannerClientHandler.clearState();
        DepositClaimerOutlineRenderer.clearOutline();
        DepositClaimerInstanceHolder.clear();
        DepositDetectionOutlineRenderer.reset();
        MinerEffectsGenerator.clearState();
        MineHeadModels.clear();
    }

    @SubscribeEvent
    public static void onModelBakingCompleted(ModelEvent.BakingCompleted event) {
        MineHeadModels.clear();
    }

    @SubscribeEvent
    public static void onLoadComplete(FMLLoadCompleteEvent event) {
        ModContainer rnsContainer = ModList.get()
                .getModContainerById(CreateRNS.ID)
                .orElseThrow(() -> new IllegalStateException("RNS mod container missing on LoadComplete"));
        Supplier<IConfigScreenFactory> configScreen = () -> ConfigurationScreen::new;
        rnsContainer.registerExtensionPoint(IConfigScreenFactory.class, configScreen);
    }

    @SubscribeEvent
    public static void onScrollInput(InputEvent.MouseScrollingEvent e) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.player != null && mc.screen == null) {
            var mainItem = p.getMainHandItem();
            var offItem = p.getOffhandItem();
            var scrollDelta = e.getScrollDeltaY();

            // Scanner - sneaking
            if (p.level().isClientSide() && p.isShiftKeyDown() && (mainItem.is(RNSItems.DEPOSIT_SCANNER.get()) ||
                    offItem.is(RNSItems.DEPOSIT_SCANNER.get()))) {
                if (scrollDelta > 0) {
                    DepositScannerClientHandler.scrollUp();
                } else if (scrollDelta < 0) {
                    DepositScannerClientHandler.scrollDown();
                }
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onMouseButtonPre(InputEvent.MouseButton.Pre event) {
        if (event.getAction() != InputConstants.PRESS || !Mods.JOURNEY.isLoaded()) return;
        RNSJourneyMap.onMouseClick(event);
    }

    @SubscribeEvent
    public static void onRegisterParticleProviders(RegisterParticleProvidersEvent event) {
        RNSParticleTypes.RESONANCE.register(RNSParticleTypes.RESONANCE_TYPE.get(), event);
        RNSParticleTypes.STABILIZING_RESONANCE.register(RNSParticleTypes.STABILIZING_RESONANCE_TYPE.get(), event);
        RNSParticleTypes.SHATTERING_RESONANCE.register(RNSParticleTypes.SHATTERING_RESONANCE_TYPE.get(), event);
    }

    @SubscribeEvent
    public static void onRecipesUpdatedEvent(RecipesUpdatedEvent event) {
        MiningRecipeLookup.invalidate(true);
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        var tooltip = event.getToolTip();
        var itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        var alwaysTooltipKey = "item." + itemId.getNamespace() + "." + itemId.getPath() + ".tooltip.always";
        var descriptionBasedKey = stack.getDescriptionId() + ".tooltip.always";
        for (int i = 1;;++i) {
            if (I18n.exists(alwaysTooltipKey + i)) {
                tooltip.add(Component.translatable(alwaysTooltipKey + i));
            } else if (I18n.exists(descriptionBasedKey + i)) {
                tooltip.add(Component.translatable(descriptionBasedKey + i));
            } else {
                break;
            }
        }
    }
}
