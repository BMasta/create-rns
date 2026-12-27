package com.bmaster.createrns;

import com.bmaster.createrns.content.deposit.worldgen.DepositStructure;
import com.bmaster.createrns.content.deposit.worldgen.ManualStructurePlacement;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Supplier;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class RNSStructures {
    private static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, CreateRNS.ID);
    private static final DeferredRegister<StructurePlacementType<?>> STRUCTURE_PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, CreateRNS.ID);

    public static final Supplier<StructureType<DepositStructure>> DEPOSIT = STRUCTURE_TYPES.register(
            "deposit", () -> () -> DepositStructure.CODEC);
    public static final Supplier<StructurePlacementType<ManualStructurePlacement>> MANUAL_DEPOSIT_PLACEMENT =
            STRUCTURE_PLACEMENTS.register("manual_deposit", () -> () -> ManualStructurePlacement.CODEC);

    public static void register(IEventBus modBus) {
        STRUCTURE_TYPES.register(modBus);
        STRUCTURE_PLACEMENTS.register(modBus);
    }
}
