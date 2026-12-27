package com.bmaster.createrns;

import com.bmaster.createrns.content.deposit.info.IDepositIndex;
import com.bmaster.createrns.content.deposit.worldgen.DepositStructure;
import com.bmaster.createrns.content.deposit.worldgen.ManualStructurePlacement;
import com.bmaster.createrns.infrastructure.command.DebugCommand;
import com.bmaster.createrns.infrastructure.command.DepositCommand;
import com.bmaster.createrns.infrastructure.command.ScannerCommand;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.KineticStats;
import com.simibubi.create.foundation.item.TooltipModifier;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.createmod.catnip.lang.FontHelper;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Supplier;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSMisc {
    // Item tooltips
    static {
        CreateRNS.REGISTRATE.setTooltipModifierFactory(item ->
                new ItemDescription.Modifier(item, FontHelper.Palette.STANDARD_CREATE)
                        .andThen(TooltipModifier.mapNull(KineticStats.create(item))));
    }

    // Capabilities
    public static final Capability<IDepositIndex> DEPOSIT_INDEX =
            CapabilityManager.get(new CapabilityToken<>() {});

    // Creative tab
    public static final RegistryEntry<CreativeModeTab> MAIN_TAB = CreateRNS.REGISTRATE.defaultCreativeTab(
                    CreateRNS.ID, c -> c
                            .icon(RNSItems.DEPOSIT_SCANNER::asStack)
                            .build())
            .register();

    // Commands
    public static final LiteralArgumentBuilder<CommandSourceStack> RNS_COMMAND = Commands.literal("rns")
            .then(DebugCommand.CMD)
            .then(DepositCommand.CMD)
            .then(ScannerCommand.CMD);

    // Structure types
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, CreateRNS.ID);

    private static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, CreateRNS.ID);

    public static final Supplier<StructureType<DepositStructure>> DEPOSIT_STRUCTURE = STRUCTURE_TYPES.register(
            "deposit", () -> () -> DepositStructure.CODEC);

    public static final Supplier<StructurePlacementType<ManualStructurePlacement>> MANUAL_DEPOSIT_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("manual_deposit", () -> () -> ManualStructurePlacement.CODEC);

    public static void register(IEventBus modBus) {
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PLACEMENTS.register(modBus);
    }
}
