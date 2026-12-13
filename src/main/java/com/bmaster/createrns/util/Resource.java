package com.bmaster.createrns.util;

import com.mojang.datafixers.util.Either;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Resource {
    public static Resource of(Item item) {
        return new Resource(Either.left(item));
    }

    public static Resource of(Fluid fluid) {
        return new Resource(Either.right(fluid));
    }

    private final Either<Item, Fluid> itemOrFluid;

    private Resource(Either<Item, Fluid> itemOrFluid) {
        this.itemOrFluid = itemOrFluid;
    }

    public boolean isItem() {
        return itemOrFluid.left().isPresent();
    }

    public boolean isFluid() {
        return itemOrFluid.right().isPresent();
    }

    public boolean isEmpty() {
        return map(item -> item == Items.AIR, fluid -> fluid == Fluids.EMPTY);
    }

    public Optional<Item> item() {
        return itemOrFluid.left();
    }

    public Optional<Fluid> fluid() {
        return itemOrFluid.right();
    }

    public Resource ifItem(Consumer<Item> action) {
        itemOrFluid.ifLeft(action);
        return this;
    }

    public Resource ifFluid(Consumer<Fluid> action) {
        itemOrFluid.ifRight(action);
        return this;
    }

    public <T> T map(Function<Item, T> itemMapper, Function<Fluid, T> fluidMapper) {
        return itemOrFluid.map(itemMapper, fluidMapper);
    }

    public ResourceStack stack(int quantity) {
        return map(item -> ResourceStack.of(new ItemStack(item, quantity)),
                fluid -> ResourceStack.of(new FluidStack(fluid, quantity)));
    }

    public ResourceLocation id() {
        return map(BuiltInRegistries.ITEM::getKey, BuiltInRegistries.FLUID::getKey);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Resource resource && itemOrFluid.equals(resource.itemOrFluid);
    }

    @Override
    public int hashCode() {
        return itemOrFluid.hashCode();
    }

    @Override
    public String toString() {
        return id().toString();
    }
}
