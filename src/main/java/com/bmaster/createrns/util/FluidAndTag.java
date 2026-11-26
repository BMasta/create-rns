package com.bmaster.createrns.util;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

public record FluidAndTag(Fluid fluid, @Nullable CompoundTag tag) {
    public static FluidAndTag of(FluidStack stack) {
        var tag = stack.getTag();
        return new FluidAndTag(stack.getFluid(), tag == null ? null : tag.copy());
    }
}
