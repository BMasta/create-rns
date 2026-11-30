package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class FluidCatalyst extends Catalyst {
    public static @Nullable FluidCatalyst fromContraption(BearingContraption contraption) {
        var tank = contraption.getStorage().getFluids();
        if (tank.getTanks() == 0) return null;
        return new FluidCatalyst(tank);
    }

    public final IFluidHandler tank;

    public FluidCatalyst(IFluidHandler tank) {
        this.tank = tank;
    }
}
