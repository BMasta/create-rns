package com.bmaster.createrns.util.codec;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;

/** Preserves both decoding errors, unlike Minecraft 1.20's XOR codec. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public record XorCodec<F, S>(Codec<F> first, Codec<S> second) implements Codec<Either<F, S>> {
    @Override
    public <T> DataResult<Pair<Either<F, S>, T>> decode(DynamicOps<T> ops, T input) {
        DataResult<Pair<Either<F, S>, T>> firstRead = first.decode(ops, input)
                .map(pair -> pair.mapFirst(Either::left));
        DataResult<Pair<Either<F, S>, T>> secondRead = second.decode(ops, input)
                .map(pair -> pair.mapFirst(Either::right));

        if (firstRead.result().isPresent()) {
            if (secondRead.result().isPresent()) {
                return DataResult.error(() -> "Both alternatives read successfully, but only one was expected",
                        firstRead.result().orElseThrow());
            }
            return firstRead;
        }
        if (secondRead.result().isPresent()) return secondRead;
        return firstRead.apply2((firstValue, secondValue) -> secondValue, secondRead);
    }

    @Override
    public <T> DataResult<T> encode(Either<F, S> input, DynamicOps<T> ops, T prefix) {
        return input.map(value -> first.encode(value, ops, prefix), value -> second.encode(value, ops, prefix));
    }
}
