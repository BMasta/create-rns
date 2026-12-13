package com.bmaster.createrns.content.deposit.mining.recipe;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.util.ResourceStack;
import com.bmaster.createrns.util.StrictOptionalField;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class Yield {
    public static final Codec<Yield> CODEC = RecordCodecBuilder.create(i -> i.group(
                    StrictOptionalField.of("chance", Codec.floatRange(0, 1), 1f)
                            .forGetter(y -> y.chance),
                    WeightedResourceStack.CODEC.listOf().fieldOf("options")
                            .forGetter(y -> y.options),
                    StrictOptionalField.of("catalysts", ResourceLocation.CODEC.listOf())
                            .forGetter(y -> y.crsIds.isEmpty() ? Optional.empty() : Optional.of(y.crsIds)),
                    StrictOptionalField.of("emi_slot_color", Codec.INT, 0)
                            .forGetter(y -> y.emiSlotColor))
            .apply(i, Yield::new));

    public static final Codec<Yield> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
                    StrictOptionalField.of("chance", Codec.FLOAT, 1f)
                            .forGetter(y -> y.chance),
                    WeightedResourceStack.STREAM_CODEC.listOf().fieldOf("options")
                            .forGetter(y -> y.options),
                    StrictOptionalField.of("catalysts", ResourceLocation.CODEC.listOf())
                            .forGetter(y -> y.crsIds.isEmpty() ? Optional.empty() : Optional.of(y.crsIds)),
                    StrictOptionalField.of("emi_slot_color", Codec.INT, 0)
                            .forGetter(y -> y.emiSlotColor))
            .apply(i, Yield::new));

    public final float chance;
    public List<WeightedResourceStack> options;
    public final int emiSlotColor;

    private final List<ResourceLocation> crsIds;
    private List<Holder<CatalystRequirementSet>> crsList = List.of();
    private long totalWeight = 0;

    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    protected Yield(float chance, List<WeightedResourceStack> options, Optional<List<ResourceLocation>> crsIds, int emiSlotColor) {
        this.chance = chance;
        this.options = options;
        this.crsIds = crsIds.orElseGet(List::of).stream().distinct().toList();
        this.emiSlotColor = emiSlotColor;
    }

    public long getTotalWeight() {
        if (totalWeight == 0) totalWeight = options.stream().mapToLong(option -> option.weight).sum();
        return totalWeight;
    }

    public Optional<ResourceStack> roll(RandomSource rng, CatalystEffects effects) {
        float scaledChance = Math.min(chance * effects.chanceMult(), 1f);
        if (scaledChance <= 0 || scaledChance <= rng.nextFloat()) return Optional.empty();

        double threshold = rng.nextFloat() * (double) getTotalWeight();
        var selected = options.get(options.size() - 1);
        for (var option : options) {
            if (threshold < option.weight) {
                selected = option;
                break;
            }
            threshold -= option.weight;
        }
        var result = selected.stack(effects.countMult());
        if (result.isEmpty()) return Optional.empty();
        if (scaledChance < 1) {
            CreateRNS.LOGGER.trace("Successfully rolled for {} ({}% chance)",
                    result, (int) (scaledChance * 100));
        }
        return Optional.of(result);
    }

    public boolean initialize(RegistryAccess access) {
        var resolved = new ArrayList<WeightedResourceStack>();
        for (var option : options) {
            if (!option.initialize(access)) return false;
            if (!option.resource().isEmpty()) resolved.add(option);
        }
        options = List.copyOf(resolved);
        totalWeight = 0;

        var resolvedCatalysts = new ArrayList<Holder<CatalystRequirementSet>>(crsIds.size());
        for (var catalystId : crsIds) {
            try {
                resolvedCatalysts.add(CatalystRequirementSet.get(access, catalystId));
            } catch (RuntimeException e) {
                CreateRNS.LOGGER.error("Failed to get element {}", catalystId);
                return false;
            }
        }
        crsList = List.copyOf(resolvedCatalysts);
        return true;
    }

    public List<ResourceLocation> getCRSIds() {
        return crsIds;
    }

    public CatalystEffects effectsFrom(Set<ResourceLocation> activeCatalysts) {
        float chanceMult = 1;
        double countMult = 1;
        for (var holder : crsList) {
            var catalyst = holder.value();
            if (activeCatalysts.contains(CatalystRequirementSet.id(holder))) {
                chanceMult *= catalyst.chanceMult;
                countMult *= catalyst.countMult;
            } else if (!catalyst.optional) {
                return CatalystRequirementSet.CatalystEffects.DISABLE;
            }
        }
        return new CatalystEffects(chanceMult, countMult);
    }

    public List<Holder<CatalystRequirementSet>> getCRSes() {
        return crsList;
    }
}
