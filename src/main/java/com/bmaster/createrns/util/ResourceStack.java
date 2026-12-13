package com.bmaster.createrns.util;

import com.mojang.datafixers.util.Either;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Optional;
import java.util.function.Consumer;

public class ResourceStack {
    public static ResourceStack of(Item item) {
        return of(new ItemStack(item, 1));
    }

    public static ResourceStack of(ItemStack itemStack) {
        return new ResourceStack(Either.left(itemStack), true);
    }

    public static ResourceStack of(FluidStack fluidStack) {
        return new ResourceStack(Either.right(fluidStack), false);
    }

    private final boolean isItem;
    private final Either<ItemStack, FluidStack> itemOrFluidStack;

    private ResourceStack(Either<ItemStack, FluidStack> itemOrFluidStack, boolean isItem) {
        this.itemOrFluidStack = itemOrFluidStack;
        this.isItem = isItem;
    }

    public boolean isItem() {
        return isItem;
    }

    public boolean isFluid() {
        return !isItem;
    }

    public Optional<ItemStack> item() {
        return itemOrFluidStack.left();
    }

    public Optional<FluidStack> fluid() {
        return itemOrFluidStack.right();
    }

    public boolean isEmpty() {
        return itemOrFluidStack.map(ItemStack::isEmpty, FluidStack::isEmpty);
    }

    public ResourceStack ifItem(Consumer<ItemStack> action) {
        itemOrFluidStack.ifLeft(action);
        return this;
    }

    public ResourceStack ifFluid(Consumer<FluidStack> action) {
        itemOrFluidStack.ifRight(action);
        return this;
    }

    public ResourceStack copyWithQuantity(int quantity) {
        return new ResourceStack(itemOrFluidStack.mapBoth(
                is -> is.copyWithCount(quantity),
                fs -> fs.copyWithAmount(quantity)),
                isItem);
    }

    @Override
    public String toString() {
        return itemOrFluidStack.map(Object::toString, Object::toString);
    }
}
