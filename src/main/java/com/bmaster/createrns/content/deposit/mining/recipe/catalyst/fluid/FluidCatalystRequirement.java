package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementType;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
import com.bmaster.createrns.util.FluidAndComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class FluidCatalystRequirement extends CatalystRequirement {
    public static final MapCodec<FluidCatalystRequirement> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    RegistryCodecs.homogeneousList(Registries.FLUID).validate(fluids ->
                                    fluids.unwrapKey().isEmpty() && fluids.stream().anyMatch(f -> f.value() == Fluids.EMPTY)
                                            ? DataResult.error(() -> "Fluid must not be minecraft:empty")
                                            : DataResult.success(fluids))
                            .fieldOf("fluid").forGetter((FluidCatalystRequirement c) -> c.fluids),
                    Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount").forGetter(c -> c.amount))
            .apply(i, FluidCatalystRequirement::new));

    protected static final Set<Class<? extends Catalyst>> RELEVANT_CATALYST_TYPES = Set.of(FluidCatalyst.class);

    public final HolderSet<Fluid> fluids;
    public final int amount;

    public FluidCatalystRequirement(FluidStack fluidStack) {
        this(HolderSet.direct(fluidStack.getFluidHolder()), fluidStack.getAmount());
    }

    public FluidCatalystRequirement(HolderSet<Fluid> fluids, int amount) {
        // Deduplicate explicit lists while preserving their order. Tags are guaranteed to contain unique elements.
        this.fluids = fluids.unwrapKey().isPresent() ? fluids : HolderSet.direct(fluids.stream().distinct().toList());
        this.amount = amount;
    }

    @Override
    public CatalystRequirementType<FluidCatalystRequirement, FluidCatalystReservation> type() {
        return CatalystRequirementType.FLUID;
    }

    @Override
    public Set<Class<? extends Catalyst>> relevantCatalystTypes() {
        return RELEVANT_CATALYST_TYPES;
    }

    @Override
    public boolean isSatisfiedBy(Collection<Catalyst> catalysts) {
        for (var c : catalysts) {
            if (c instanceof FluidCatalyst) return true;
        }
        return false;
    }

    @Override
    public boolean reserve(Collection<Catalyst> catalysts, CatalystReservations reservations) {
        var res = reservations.getForType(type());
        // Accept any component variant, retaining its actual data for the tank's drain requests
        var candidates = new LinkedHashMap<FluidAndComponents, FluidStack>();
        for (var catalyst : catalysts) {
            if (!(catalyst instanceof FluidCatalyst fluidCatalyst)) continue;
            var tank = fluidCatalyst.tank;
            for (int i = 0; i < tank.getTanks(); i++) {
                var stack = tank.getFluidInTank(i);
                if (stack.isEmpty() || !stack.is(fluids)) continue;
                var candidate = stack.copyWithAmount(1);
                candidates.putIfAbsent(FluidAndComponents.of(candidate), candidate);
            }
        }
        var pending = new ArrayList<FluidStack>();
        int remaining = amount;
        for (var fluid : fluids) {
            if (remaining == 0) break;
            if (fluid.value() == Fluids.EMPTY) continue;
            for (var candidate : candidates.values()) {
                if (candidate.getFluid() != fluid.value()) continue;
                var reserved = res.getMatchingFluidStack(candidate).orElse(null);
                int reservedAmount = reserved == null ? 0 : reserved.getAmount();
                int requested = (int) Math.min(Integer.MAX_VALUE, (long) remaining + reservedAmount);
                int available = FluidCatalystReservation.availableToDrain(catalysts, candidate.copyWithAmount(requested));
                int additional = Math.min(remaining, available - reservedAmount);
                if (additional <= 0) continue;
                pending.add(candidate.copyWithAmount(additional));
                remaining -= additional;
                if (remaining == 0) break;
            }
        }
        if (remaining > 0) return false;

        // Only commit the plan once the entire requirement is satisfied
        for (var stack : pending) {
            var reserved = res.getMatchingFluidStack(stack).orElse(null);
            if (reserved == null) res.addFluidStack(stack);
            else reserved.grow(stack.getAmount());
        }
        return true;
    }
}
