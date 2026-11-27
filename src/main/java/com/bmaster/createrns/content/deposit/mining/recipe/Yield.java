package com.bmaster.createrns.content.deposit.mining.recipe;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet.CatalystEffects;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.StrictOptionalField;
import com.bmaster.createrns.util.codec.ItemWithFallbacks;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
                    WeightedItemStack.CODEC.listOf().fieldOf("items")
                            .forGetter(y -> y.items),
                    StrictOptionalField.of("catalysts", ResourceLocation.CODEC.listOf())
                            .forGetter(y -> y.crsIds.isEmpty() ? Optional.empty() : Optional.of(y.crsIds)),
                    StrictOptionalField.of("emi_slot_color", Codec.INT, 0)
                            .forGetter(y -> y.emiSlotColor))
            .apply(i, Yield::new));

    public static final Codec<Yield> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
                    StrictOptionalField.of("chance", Codec.FLOAT, 1f)
                            .forGetter(y -> y.chance),
                    WeightedItemStack.STREAM_CODEC.listOf().fieldOf("items")
                            .forGetter(y -> y.items),
                    StrictOptionalField.of("catalysts", ResourceLocation.CODEC.listOf())
                            .forGetter(y -> y.crsIds.isEmpty() ? Optional.empty() : Optional.of(y.crsIds)),
                    StrictOptionalField.of("emi_slot_color", Codec.INT, 0)
                            .forGetter(y -> y.emiSlotColor))
            .apply(i, Yield::new));

    public final float chance;
    public List<WeightedItemStack> items;
    public final int emiSlotColor;

    private final List<ResourceLocation> crsIds;
    private List<Holder<CatalystRequirementSet>> crsList = List.of();
    private long totalWeight = 0;

    public long getTotalWeight() {
        if (totalWeight == 0) {
            totalWeight = items.stream()
                    .map(y -> (long) y.weight)
                    .reduce(Long::sum)
                    .orElseThrow();
        }
        return totalWeight;
    }

    public ItemStack roll(RandomSource rng, CatalystEffects catalystEffects) {
        float scaledChance = Math.min(chance * catalystEffects.chanceMult(), 1);
        if (scaledChance <= 0 || scaledChance <= rng.nextFloat()) return ItemStack.EMPTY;

        float threshold = rng.nextFloat();
        float accChance = 0;
        ItemStack result = items.get(items.size() - 1).itemStack(catalystEffects.countMult());

        for (var wis : items) {
            accChance += (float) wis.weight / getTotalWeight();
            if (accChance > threshold) {
                if (wis.item != Items.AIR) result = wis.itemStack(catalystEffects.countMult());

                break;
            }
        }
        if (scaledChance < 1 && !result.isEmpty()) {
            CreateRNS.LOGGER.trace("Successfully rolled for {} {} ({}% chance)",
                    result.getCount(), result.getItem(), (int) (scaledChance * 100));
        }

        return result;
    }

    public boolean initialize(RegistryAccess access) {
        items = items.stream()
                .filter(wis -> wis.initialize(access))
                .toList();
        if (items.isEmpty()) return false;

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

    public static class WeightedItemStack {
        public static final int DEFAULT_WEIGHT = 1;
        // Matches Item.ABSOLUTE_MAX_STACK_SIZE in 1.21 for datapack compatibility.
        public static final int MAX_COUNT = 99;
        private static final double COUNT_ROUNDING_TOLERANCE = 0.01;
        private static final MapCodec<ItemWithFallbacks> STRICT_ITEM_FIELD =
                ItemWithFallbacks.STRICT_RESOLVABLE_CODEC.fieldOf("item");
        private static final MapCodec<ItemWithFallbacks> LENIENT_ITEM_FIELD =
                ItemWithFallbacks.LENIENT_CODEC.fieldOf("item");

        public final int count;
        public final int weight;
        public final boolean compat;
        public Item item;
        protected final ItemWithFallbacks itemData;

        public static final Codec<WeightedItemStack> CODEC = RecordCodecBuilder.<WeightedItemStack>mapCodec(i -> i.group(
                                StrictOptionalField.of("count", Codec.intRange(1, MAX_COUNT), 1)
                                        .forGetter((WeightedItemStack wis) -> wis.count),
                                StrictOptionalField.of("weight", Codec.intRange(1, Integer.MAX_VALUE), DEFAULT_WEIGHT)
                                        .forGetter((WeightedItemStack wis) -> wis.weight),
                                StrictOptionalField.of("compat", Codec.BOOL, false)
                                        .forGetter((WeightedItemStack wis) -> wis.compat))
                        .apply(i, (count, weight, compat) -> new WeightedItemStack(ItemWithFallbacks.EMPTY, count, weight, compat)))
                .dependent(
                        LENIENT_ITEM_FIELD,
                        wis -> Pair.of(wis.itemData, wis.compat ? LENIENT_ITEM_FIELD : STRICT_ITEM_FIELD),
                        (wis, itemData) -> new WeightedItemStack(itemData, wis.count, wis.weight, wis.compat)
                )
                .codec();

        public static final Codec<WeightedItemStack> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
                        LENIENT_ITEM_FIELD
                                .forGetter(wis -> wis.itemData),
                        StrictOptionalField.of("count", Codec.INT, 1)
                                .forGetter((WeightedItemStack wis) -> wis.count),
                        StrictOptionalField.of("weight", Codec.INT, DEFAULT_WEIGHT)
                                .forGetter((WeightedItemStack wis) -> wis.weight),
                        StrictOptionalField.of("compat", Codec.BOOL, false)
                                .forGetter((WeightedItemStack wis) -> wis.compat))
                .apply(i, WeightedItemStack::new));

        public WeightedItemStack(ItemWithFallbacks itemData, int count, int weight, boolean compat) {
            this.itemData = itemData;
            this.item = itemData.value();
            this.count = count;
            this.weight = weight;
            this.compat = compat;
        }

        public boolean initialize(RegistryAccess access) {
            if (!itemData.resolve(access, compat)) return false;
            item = itemData.value();
            return item != Items.AIR;
        }

        public ItemStack itemStack() {
            return itemStack(1d);
        }

        public int scaledCount(double multiplier) {
            double rounded = Math.floor(count * multiplier + COUNT_ROUNDING_TOLERANCE);
            return (int) Math.min(rounded, MAX_COUNT);
        }

        public ItemStack itemStack(double multiplier) {
            if (item == Items.AIR) return ItemStack.EMPTY;
            int scaledCount = scaledCount(multiplier);
            return scaledCount == 0 ? ItemStack.EMPTY : new ItemStack(item, scaledCount);
        }
    }

    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    protected Yield(float chance, List<WeightedItemStack> items, Optional<List<ResourceLocation>> crsIds, int emiSlotColor) {
        this.chance = chance;
        this.items = items;
        this.crsIds = crsIds.orElseGet(List::of).stream().distinct().toList();
        this.emiSlotColor = emiSlotColor;
    }
}
