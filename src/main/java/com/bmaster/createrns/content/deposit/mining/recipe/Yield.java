package com.bmaster.createrns.content.deposit.mining.recipe;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.util.ResourceStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.RandomSource;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class Yield {
    public static final Codec<Yield> CODEC = RecordCodecBuilder.create(i -> i.group(
                    Codec.floatRange(0, 1).optionalFieldOf("chance", 1f)
                            .forGetter(y -> y.chance),
                    WeightedResourceStack.CODEC.listOf().fieldOf("options")
                            .forGetter(y -> y.options),
                    RegistryFixedCodec.create(CatalystRequirementSet.REGISTRY_KEY).listOf()
                            .optionalFieldOf("catalysts", List.of())
                            .forGetter(y -> y.crsList),
                    ExtraCodecs.ARGB_COLOR_CODEC.optionalFieldOf("emi_slot_color", 0)
                            .forGetter(y -> y.emiSlotColor))
            .apply(i, Yield::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, Yield> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, y -> y.chance,
            WeightedResourceStack.STREAM_CODEC.apply(ByteBufCodecs.list()), y -> y.options,
            ByteBufCodecs.holderRegistry(CatalystRequirementSet.REGISTRY_KEY).apply(ByteBufCodecs.list()),
            y -> y.crsList,
            ByteBufCodecs.INT, y -> y.emiSlotColor,
            Yield::new
    );

    public final float chance;
    public List<WeightedResourceStack> options;
    public final int emiSlotColor;

    private final List<ResourceLocation> crsIds;
    private final List<Holder<CatalystRequirementSet>> crsList;
    private long totalWeight = 0;

    private Yield(float chance, List<WeightedResourceStack> options,
            List<Holder<CatalystRequirementSet>> crsList, int emiSlotColor) {
        this.chance = chance;
        this.options = options;

        var idSet = new HashSet<>();
        this.crsIds = new ArrayList<>();
        this.crsList = new ArrayList<>();
        for (var crs : crsList) {
            var id = CatalystRequirementSet.id(crs);
            if (!idSet.add(id)) continue;
            this.crsIds.add(id);
            this.crsList.add(crs);
        }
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
        var selected = options.getLast();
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
