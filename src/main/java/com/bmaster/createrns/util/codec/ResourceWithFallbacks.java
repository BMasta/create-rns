package com.bmaster.createrns.util.codec;

import com.bmaster.createrns.CreateRNS;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.math.MethodsReturnNonnullByDefault;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.tags.TagKey;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public abstract class ResourceWithFallbacks<T> {
    private static final Codec<List<ResourceOrTagLocation>> FALLBACK_LIST_CODEC =
            discardPartialOnError(ResourceOrTagLocation.CODEC.listOf());

    protected static <T, F extends ResourceWithFallbacks<T>> Codec<F> createCodec(
            BiFunction<List<ResourceOrTagLocation>, Boolean, F> factory, boolean lenient
    ) {
        return Codec.either(ResourceOrTagLocation.CODEC, FALLBACK_LIST_CODEC).comapFlatMap(
                serialized -> {
                    var fallback = serialized.map(
                            entry -> factory.apply(List.of(entry), false),
                            entries -> factory.apply(entries, true)
                    );
                    if (!lenient && fallback.originalEntries.isEmpty()) {
                        return DataResult.error(() -> "No " + fallback.resourceLogIdentifier()
                                + " resources or tags specified");
                    }
                    return DataResult.success(fallback);
                },
                fallback -> !fallback.encodedAsList && fallback.originalEntries.size() == 1
                        ? Either.left(fallback.originalEntries.get(0))
                        : Either.right(fallback.originalEntries)
        );
    }

    /// Tags must be resolved later, once live registry data is available.
    protected static <T, F extends ResourceWithFallbacks<T>> DataResult<F> validateResolvable(F fallback) {
        if (fallback.originalEntries.stream().anyMatch(ResourceOrTagLocation::isTag)
                || fallback.originalEntries.stream().anyMatch(entry -> {
                    var value = fallback.registry().getValue(entry.id());
                    return value != null && value != fallback.emptyFallbackValue();
                })) {
            return DataResult.success(fallback);
        }
        return DataResult.error(() -> "None of the " + fallback.resourceLogIdentifier()
                + " resources or tags resolved: "
                + fallback.originalEntries.stream().map(ResourceOrTagLocation::encode).toList());
    }

    private static <T> Codec<T> discardPartialOnError(Codec<T> codec) {
        return codec.mapResult(new Codec.ResultFunction<>() {
            @Override
            public <O> DataResult<Pair<T, O>> apply(
                    DynamicOps<O> ops, O input, DataResult<Pair<T, O>> result
            ) {
                var error = result.error().orElse(null);
                return error == null ? result : DataResult.error(error::message);
            }

            @Override
            public <O> DataResult<O> coApply(
                    DynamicOps<O> ops, T input, DataResult<O> result
            ) {
                return result;
            }
        });
    }

    protected final List<ResourceOrTagLocation> originalEntries;
    protected final boolean encodedAsList;
    private T value;

    public T value() {
        return value;
    }

    public boolean resolve(RegistryAccess access, boolean lenient) {
        var report = new ArrayList<String>();
        var registry = registry();
        var lookup = access.lookupOrThrow(registry.getRegistryKey());
        var resourceName = resourceLogIdentifier();

        T resolved = null;
        for (var entry : originalEntries) {
            if (!entry.isTag()) {
                resolved = registry.getValue(entry.id());
                if (resolved == emptyFallbackValue()) resolved = null;
                if (resolved == null) {
                    report.add("Could not resolve " + resourceName + " \"" + entry.id() + "\"");
                    continue;
                }
            } else {
                var tag = TagKey.create(registry.getRegistryKey(), entry.id());
                var named = lookup.get(tag).orElse(null);
                if (named == null) {
                    report.add("Could not resolve " + resourceName + " tag \"#" + entry.id() + "\"");
                    continue;
                }

                resolved = named.stream().map(Holder::value).findFirst().orElse(null);
                if (resolved == null) {
                    report.add("Tag \"#" + entry.id() + "\" does not contain any " + resourceName + " resources");
                    continue;
                }

                // One Enough Item can substitute tag results through resource stacks.
                resolved = resolveFromResourceStack(resolved);
            }
            break;
        }

        if (lenient && resolved == null) resolved = emptyFallbackValue();
        if (!lenient && (resolved == null || resolved == emptyFallbackValue())) {
            if (resolved != null) {
                report.add("Resolved " + resourceName + " resource is empty: "
                        + originalEntries.stream().map(ResourceOrTagLocation::encode).toList());
            }
            if (report.isEmpty()) report.add("No " + resourceName + " resources or tags specified");
            for (var line : report) CreateRNS.LOGGER.error(line);
            return false;
        }
        value = resolved;
        return true;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    protected ResourceWithFallbacks(T value, List<ResourceOrTagLocation> originalEntries, boolean encodedAsList) {
        if (originalEntries.size() > 1 && !encodedAsList) {
            throw new IllegalArgumentException("More than one fallback specified, "
                    + "but expected to be encoded as a single entry");
        }
        this.value = value;
        this.originalEntries = List.copyOf(originalEntries);
        this.encodedAsList = encodedAsList;
    }

    protected abstract IForgeRegistry<T> registry();

    protected abstract T emptyFallbackValue();

    protected abstract String resourceLogIdentifier();

    /// Optional compatibility hook for resources with a stack representation.
    protected T resolveFromResourceStack(T resource) {
        return resource;
    }
}
