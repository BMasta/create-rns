package com.bmaster.createrns.content.deposit.mining.recipe;

import com.bmaster.createrns.util.Resource;
import com.bmaster.createrns.util.ResourceStack;
import com.bmaster.createrns.util.codec.FluidWithFallbacks;
import com.bmaster.createrns.util.codec.ItemWithFallbacks;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Function;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class WeightedResourceStack {
    public static final int DEFAULT_WEIGHT = 1;
    private static final double AMOUNT_ROUNDING_TOLERANCE = 0.01;
    private static final MapCodec<ItemWithFallbacks> STRICT_ITEM_FIELD = ItemWithFallbacks.STRICT_RESOLVABLE_CODEC.fieldOf("item");
    private static final MapCodec<ItemWithFallbacks> LENIENT_ITEM_FIELD = ItemWithFallbacks.LENIENT_CODEC.fieldOf("item");
    private static final MapCodec<FluidWithFallbacks> STRICT_FLUID_FIELD = FluidWithFallbacks.STRICT_RESOLVABLE_CODEC.fieldOf("fluid");
    private static final MapCodec<FluidWithFallbacks> LENIENT_FLUID_FIELD = FluidWithFallbacks.LENIENT_CODEC.fieldOf("fluid");

    private static final Codec<WeightedResourceStack> ITEM_CODEC = RecordCodecBuilder.<WeightedResourceStack>mapCodec(i -> i.group(
                    Codec.intRange(1, Item.ABSOLUTE_MAX_STACK_SIZE).optionalFieldOf("count", 1).forGetter(s -> s.quantity),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("weight", DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    Codec.BOOL.optionalFieldOf("compat", false).forGetter(s -> s.compat))
            .apply(i, (quantity, weight, compat) -> new WeightedResourceStack(Either.left(ItemWithFallbacks.EMPTY), quantity, weight, compat)))
            .dependent(LENIENT_ITEM_FIELD,
                    s -> Pair.of(s.data.left().orElseThrow(), s.compat ? LENIENT_ITEM_FIELD : STRICT_ITEM_FIELD),
                    (s, data) -> new WeightedResourceStack(Either.left(data), s.quantity, s.weight, s.compat))
            .codec();

    private static final Codec<WeightedResourceStack> FLUID_CODEC = RecordCodecBuilder.<WeightedResourceStack>mapCodec(i -> i.group(
                    ExtraCodecs.POSITIVE_INT.fieldOf("amount").forGetter(s -> s.quantity),
                    ExtraCodecs.POSITIVE_INT.optionalFieldOf("weight", DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    Codec.BOOL.optionalFieldOf("compat", false).forGetter(s -> s.compat))
            .apply(i, (quantity, weight, compat) -> new WeightedResourceStack(Either.right(FluidWithFallbacks.EMPTY), quantity, weight, compat)))
            .dependent(LENIENT_FLUID_FIELD,
                    s -> Pair.of(s.data.right().orElseThrow(), s.compat ? LENIENT_FLUID_FIELD : STRICT_FLUID_FIELD),
                    (s, data) -> new WeightedResourceStack(Either.right(data), s.quantity, s.weight, s.compat))
            .codec();

    public static final Codec<WeightedResourceStack> CODEC = Codec.xor(ITEM_CODEC, FLUID_CODEC).xmap(
            option -> option.map(Function.identity(), Function.identity()),
            option -> option.resource().isItem() ? Either.left(option) : Either.right(option));

    public static final StreamCodec<RegistryFriendlyByteBuf, WeightedResourceStack> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.either(ItemWithFallbacks.STREAM_CODEC, FluidWithFallbacks.STREAM_CODEC), s -> s.data,
            ByteBufCodecs.INT, s -> s.quantity,
            ByteBufCodecs.INT, s -> s.weight,
            ByteBufCodecs.BOOL, s -> s.compat,
            WeightedResourceStack::new
    );

    public final int quantity;
    public final int weight;
    public final boolean compat;
    private final Either<ItemWithFallbacks, FluidWithFallbacks> data;

    private WeightedResourceStack(Either<ItemWithFallbacks, FluidWithFallbacks> data, int quantity, int weight, boolean compat) {
        this.data = data;
        this.quantity = quantity;
        this.weight = weight;
        this.compat = compat;
    }

    public Resource resource() {
        return data.map(item -> Resource.of(item.value()), fluid -> Resource.of(fluid.value()));
    }

    public boolean initialize(RegistryAccess access) {
        return data.map(item -> item.resolve(access, compat), fluid -> fluid.resolve(access, compat));
    }

    public int scaledQuantity(double multiplier) {
        double rounded = Math.floor(quantity * multiplier + AMOUNT_ROUNDING_TOLERANCE);
        int limit = resource().isItem() ? Item.ABSOLUTE_MAX_STACK_SIZE : Integer.MAX_VALUE;
        return (int) Math.min(rounded, limit);
    }

    public ResourceStack stack() {
        return stack(1d);
    }

    public ResourceStack stack(double multiplier) {
        return resource().stack(scaledQuantity(multiplier));
    }
}
