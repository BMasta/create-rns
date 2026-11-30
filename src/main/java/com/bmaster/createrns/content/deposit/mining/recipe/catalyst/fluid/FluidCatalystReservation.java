package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservation;
import com.bmaster.createrns.util.FluidAndTag;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.*;

public class FluidCatalystReservation extends CatalystReservation {
    public static int availableToDrain(Collection<Catalyst> catalysts, FluidStack stackToDrain) {
        if (stackToDrain.isEmpty()) return 0;
        int amountToDrain = stackToDrain.getAmount();
        for (var c : catalysts) {
            if (!(c instanceof FluidCatalyst fluidCat)) continue;
            amountToDrain -= fluidCat.tank.drain(new FluidStack(stackToDrain, amountToDrain), IFluidHandler.FluidAction.SIMULATE)
                    .getAmount();
            if (amountToDrain <= 0) break;
        }
        return stackToDrain.getAmount() - amountToDrain;
    }

    public static boolean drain(Collection<Catalyst> catalysts, FluidStack stackToDrain, boolean simulate) {
        if (stackToDrain.getFluid() == Fluids.EMPTY) return false;
        if (availableToDrain(catalysts, stackToDrain) < stackToDrain.getAmount()) return false;
        if (simulate) return true;

        // Drain
        int amountToDrain = stackToDrain.getAmount();
        for (var c : catalysts) {
            if (!(c instanceof FluidCatalyst fluidCat)) continue;
            amountToDrain -= fluidCat.tank.drain(new FluidStack(stackToDrain, amountToDrain), IFluidHandler.FluidAction.EXECUTE)
                    .getAmount();
            if (amountToDrain <= 0) break;
        }
        return amountToDrain == 0;
    }

    private final HashMap<FluidAndTag, FluidStack> fluidStacks;

    public FluidCatalystReservation() {
        fluidStacks = new HashMap<>();
    }

    private FluidCatalystReservation(HashMap<FluidAndTag, FluidStack> fluidStacks) {
        HashMap<FluidAndTag, FluidStack> fsTmp = new HashMap<>(fluidStacks.size());
        for (var e : fluidStacks.entrySet()) {
            fsTmp.put(e.getKey(), e.getValue().copy());
        }
        this.fluidStacks = fsTmp;
    }

    public void addFluidStack(FluidStack stack) {
        var key = FluidAndTag.of(stack);
        if (fluidStacks.containsKey(key)) throw new IllegalStateException("Fluid stack is already added");
        fluidStacks.put(key, stack);
    }

    public Optional<FluidStack> getMatchingFluidStack(FluidStack stack) {
        return Optional.ofNullable(fluidStacks.get(FluidAndTag.of(stack)));
    }

    @Override
    public FluidCatalystReservation copy() {
        return new FluidCatalystReservation(fluidStacks);
    }

    @Override
    public boolean consume(Collection<Catalyst> catalysts) {
        for (var simulate : List.of(true, false)) {
            for (var fs : fluidStacks.values()) {
                if (fs == null || fs.getAmount() == 0) continue;
                if (!drain(catalysts, fs, simulate)) {
                    CreateRNS.LOGGER.error("Failed to consume {} {} reserved for catalysts", fs.getAmount(), fs.getFluid());
                    return false;
                }
            }
        }
        return true;
    }
}
