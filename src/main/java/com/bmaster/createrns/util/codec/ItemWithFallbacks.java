package com.bmaster.createrns.util.codec;

import com.mojang.math.MethodsReturnNonnullByDefault;
import com.mojang.serialization.Codec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class ItemWithFallbacks extends ResourceWithFallbacks<Item> {
    public static final Codec<ItemWithFallbacks> LENIENT_CODEC = createCodec(ItemWithFallbacks::new, true);
    public static final Codec<ItemWithFallbacks> STRICT_CODEC = createCodec(ItemWithFallbacks::new, false);
    public static final Codec<ItemWithFallbacks> STRICT_RESOLVABLE_CODEC = STRICT_CODEC.flatXmap(
            ResourceWithFallbacks::validateResolvable, ResourceWithFallbacks::validateResolvable);

    public static final ItemWithFallbacks EMPTY = new ItemWithFallbacks(List.of(), true);

    protected ItemWithFallbacks(List<ResourceOrTagLocation> originalEntries, boolean encodedAsList) {
        this(Items.AIR, originalEntries, encodedAsList);
    }

    protected ItemWithFallbacks(
            Item value, List<ResourceOrTagLocation> originalEntries, boolean encodedAsList
    ) {
        super(value, originalEntries, encodedAsList);
    }

    @Override
    protected IForgeRegistry<Item> registry() {
        return ForgeRegistries.ITEMS;
    }

    @Override
    protected Item emptyFallbackValue() {
        return Items.AIR;
    }

    @Override
    protected String resourceLogIdentifier() {
        return "item";
    }

    @Override
    protected Item resolveFromResourceStack(Item resource) {
        return new ItemStack(resource).getItem();
    }
}
