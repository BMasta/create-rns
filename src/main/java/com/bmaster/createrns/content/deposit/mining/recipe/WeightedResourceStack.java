package com.bmaster.createrns.content.deposit.mining.recipe;

import com.bmaster.createrns.util.Resource;
import com.bmaster.createrns.util.ResourceStack;
import com.bmaster.createrns.util.StrictOptionalField;
import com.bmaster.createrns.util.codec.FluidWithFallbacks;
import com.bmaster.createrns.util.codec.ItemWithFallbacks;
import com.bmaster.createrns.util.codec.XorCodec;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.RegistryAccess;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.function.Function;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class WeightedResourceStack {
    public static final int DEFAULT_WEIGHT = 1;
    // Matches Item.ABSOLUTE_MAX_STACK_SIZE in 1.21 for datapack compatibility.
    public static final int MAX_COUNT = 99;
    private static final double AMOUNT_ROUNDING_TOLERANCE = 0.01;
    private static final MapCodec<ItemWithFallbacks> STRICT_ITEM_FIELD = ItemWithFallbacks.STRICT_RESOLVABLE_CODEC.fieldOf("item");
    private static final MapCodec<ItemWithFallbacks> LENIENT_ITEM_FIELD = ItemWithFallbacks.LENIENT_CODEC.fieldOf("item");
    private static final MapCodec<FluidWithFallbacks> STRICT_FLUID_FIELD = FluidWithFallbacks.STRICT_RESOLVABLE_CODEC.fieldOf("fluid");
    private static final MapCodec<FluidWithFallbacks> LENIENT_FLUID_FIELD = FluidWithFallbacks.LENIENT_CODEC.fieldOf("fluid");

    private static final Codec<WeightedResourceStack> ITEM_CODEC = RecordCodecBuilder.<WeightedResourceStack>mapCodec(i -> i.group(
                    StrictOptionalField.of("count", Codec.intRange(1, MAX_COUNT), 1).forGetter(s -> s.quantity),
                    StrictOptionalField.of("weight", Codec.intRange(1, Integer.MAX_VALUE), DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    StrictOptionalField.of("compat", Codec.BOOL, false).forGetter(s -> s.compat))
            .apply(i, (quantity, weight, compat) -> new WeightedResourceStack(Either.left(ItemWithFallbacks.EMPTY), quantity, weight, compat)))
            .dependent(LENIENT_ITEM_FIELD,
                    s -> Pair.of(s.data.left().orElseThrow(), s.compat ? LENIENT_ITEM_FIELD : STRICT_ITEM_FIELD),
                    (s, data) -> new WeightedResourceStack(Either.left(data), s.quantity, s.weight, s.compat))
            .codec();

    private static final Codec<WeightedResourceStack> FLUID_CODEC = RecordCodecBuilder.<WeightedResourceStack>mapCodec(i -> i.group(
                    Codec.intRange(1, Integer.MAX_VALUE).fieldOf("amount").forGetter(s -> s.quantity),
                    StrictOptionalField.of("weight", Codec.intRange(1, Integer.MAX_VALUE), DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    StrictOptionalField.of("compat", Codec.BOOL, false).forGetter(s -> s.compat))
            .apply(i, (quantity, weight, compat) -> new WeightedResourceStack(Either.right(FluidWithFallbacks.EMPTY), quantity, weight, compat)))
            .dependent(LENIENT_FLUID_FIELD,
                    s -> Pair.of(s.data.right().orElseThrow(), s.compat ? LENIENT_FLUID_FIELD : STRICT_FLUID_FIELD),
                    (s, data) -> new WeightedResourceStack(Either.right(data), s.quantity, s.weight, s.compat))
            .codec();

    public static final Codec<WeightedResourceStack> CODEC = new XorCodec<>(ITEM_CODEC, FLUID_CODEC).xmap(
            option -> option.map(Function.identity(), Function.identity()),
            option -> option.resource().isItem() ? Either.left(option) : Either.right(option));

    private static final Codec<WeightedResourceStack> ITEM_NETWORK_CODEC = RecordCodecBuilder.create(i -> i.group(
                    LENIENT_ITEM_FIELD.forGetter(s -> s.data.left().orElseThrow()),
                    StrictOptionalField.of("count", Codec.INT, 1).forGetter(s -> s.quantity),
                    StrictOptionalField.of("weight", Codec.INT, DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    StrictOptionalField.of("compat", Codec.BOOL, false).forGetter(s -> s.compat))
            .apply(i, (data, quantity, weight, compat) ->
                    new WeightedResourceStack(Either.left(data), quantity, weight, compat)));

    private static final Codec<WeightedResourceStack> FLUID_NETWORK_CODEC = RecordCodecBuilder.create(i -> i.group(
                    LENIENT_FLUID_FIELD.forGetter(s -> s.data.right().orElseThrow()),
                    Codec.INT.fieldOf("amount").forGetter(s -> s.quantity),
                    StrictOptionalField.of("weight", Codec.INT, DEFAULT_WEIGHT).forGetter(s -> s.weight),
                    StrictOptionalField.of("compat", Codec.BOOL, false).forGetter(s -> s.compat))
            .apply(i, (data, quantity, weight, compat) ->
                    new WeightedResourceStack(Either.right(data), quantity, weight, compat)));

    public static final Codec<WeightedResourceStack> STREAM_CODEC = new XorCodec<>(ITEM_NETWORK_CODEC, FLUID_NETWORK_CODEC).xmap(
            option -> option.map(Function.identity(), Function.identity()),
            option -> option.resource().isItem() ? Either.left(option) : Either.right(option));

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
        int limit = resource().isItem() ? MAX_COUNT : Integer.MAX_VALUE;
        return (int) Math.min(rounded, limit);
    }

    public ResourceStack stack() {
        return stack(1d);
    }

    public ResourceStack stack(double multiplier) {
        return resource().stack(scaledQuantity(multiplier));
    }
}
