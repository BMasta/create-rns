package com.bmaster.createrns.content.deposit.mining;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.ISidedNBTSerializable;
import com.bmaster.createrns.util.Utils;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;
import java.util.stream.Collectors;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MiningStats implements ISidedNBTSerializable<CompoundTag> {
    public static final int UPTIME_GRACE_PERIOD_TICKS = 40;

    public long minedResources = 0;
    public long consumedResources = 0;
    public final PerDepositResourceStat remainingResources = new PerDepositResourceStat();
    public final Object2LongOpenHashMap<Item> minedItems = new Object2LongOpenHashMap<>();

    private long uptimeTicks = 0;
    private long idleTicks = 0;
    private int graceTicksRemaining = -1;

    public boolean isStarted() {
        return graceTicksRemaining >= 0;
    }

    /// Empty until updated at least once after the grace period
    public OptionalDouble getUptime() {
        long elapsedTicks = uptimeTicks + idleTicks;
        return elapsedTicks > 0 ? OptionalDouble.of((double) uptimeTicks / elapsedTicks) : OptionalDouble.empty();
    }

    public boolean updateUptime(boolean mining) {
        if (!isStarted()) return false;
        if (graceTicksRemaining > 0) {
            graceTicksRemaining--;
            return false;
        }
        if (mining) uptimeTicks++;
        else idleTicks++;
        return mining;
    }

    public void start() {
        reset();
        graceTicksRemaining = UPTIME_GRACE_PERIOD_TICKS;
    }

    public void reset() {
        graceTicksRemaining = -1;
        uptimeTicks = 0;
        idleTicks = 0;
        minedResources = 0;
        consumedResources = 0;
        remainingResources.clear();
        minedItems.clear();
    }

    public long getTotalRemainingResources() {
        long total = 0;
        for (var v : remainingResources.values()) {
            if (v <= 0) continue;
            total += v;
        }
        return total;
    }

    public LinkedHashMap<Item, Float> getRates(MiningProcess process) {
        double hrs = (double) (uptimeTicks + idleTicks) / (SharedConstants.TICKS_PER_MINUTE * 60);
        return getEstimatedRates(process, 0).sequencedEntrySet().stream().collect(Collectors.toMap(
                Map.Entry::getKey,
                e -> {
                    if (hrs <= 0) return 0f;
                    return (float) (minedItems.getOrDefault(e.getKey(), 0) / hrs);
                },
                Float::sum,
                LinkedHashMap::new
        ));
    }

    public List<Holder<CatalystRequirementSet>> getActiveCRSes(MiningProcess process) {
        return process.innerProcesses.stream()
                .flatMap(ip -> ip.catalystHandler.getCurrentActiveCRSes().stream())
                .distinct()
                .map(crsId -> CatalystRequirementSet.get(process.level.registryAccess(), crsId))
                .sorted(Comparator.comparingInt(crs -> crs.value().displayPriority))
                .toList();
    }

    public LinkedHashMap<Item, Float> getEstimatedRates(MiningProcess process, int progressPerTick) {
        var rates = new Object2FloatOpenHashMap<Item>();

        float uptime = (float) getUptime().orElse(1d);

        for (var ip : process.innerProcesses) {
            var yields = ip.recipe.getYields();
            for (int i = 0; i < yields.size(); ++i) {
                var y = yields.get(i);
                var effects = ip.catalystHandler.getCurrentCatalystEffects(i);
                float chance = Math.min(y.chance * effects.chanceMult(), 1f);
                if (chance <= 0f) continue;
                for (var wis : y.items) {
                    float count = wis.scaledCount(effects.countMult());
                    float rate = count * chance * wis.weight / y.getTotalWeight() * uptime / ip.maxProgress;
                    rates.addTo(wis.item, rate);
                }
            }
        }

        var progressPerHour = 60 * SharedConstants.TICKS_PER_MINUTE * progressPerTick;
        return rates.object2FloatEntrySet().stream()
                .sorted((first, second) -> {
                    float firstRate = first.getFloatValue();
                    float secondRate = second.getFloatValue();
                    // First sort by rate
                    if (firstRate != secondRate) return -Float.compare(firstRate, secondRate);
                    // Then by item id
                    var firstId = BuiltInRegistries.ITEM.getKeyOrNull(first.getKey());
                    var secondId = BuiltInRegistries.ITEM.getKeyOrNull(second.getKey());
                    if (firstId == null) return secondId == null ? 0 : 1;
                    if (secondId == null) return -1;
                    return firstId.toString().compareToIgnoreCase(secondId.toString());
                })
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getFloatValue() * progressPerHour,
                        (a, b) -> b, LinkedHashMap::new));
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider, boolean clientPacket) {
        var tag = new CompoundTag();

        tag.putInt("grace_ticks_remaining", graceTicksRemaining);
        tag.putLong("uptime_ticks", uptimeTicks);
        tag.putLong("idle_ticks", idleTicks);
        tag.putLong("mined_resources", minedResources);
        tag.putLong("consumed_resources", consumedResources);

        var remainingTag = new CompoundTag();
        for (var e : remainingResources.object2LongEntrySet()) {
            remainingTag.putLong(BuiltInRegistries.BLOCK.getKey(e.getKey()).toString(), e.getLongValue());
        }
        tag.put("remaining_resources", remainingTag);

        var minedItemsTag = new CompoundTag();
        for (var e : minedItems.object2LongEntrySet()) {
            minedItemsTag.putLong(BuiltInRegistries.ITEM.getKey(e.getKey()).toString(), e.getLongValue());
        }
        tag.put("mined_items", minedItemsTag);

        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag, boolean clientPacket) {
        reset();

        graceTicksRemaining = tag.getInt("grace_ticks_remaining");
        uptimeTicks = tag.getLong("uptime_ticks");
        idleTicks = tag.getLong("idle_ticks");
        minedResources = tag.getLong("mined_resources");
        consumedResources = tag.getLong("consumed_resources");

        remainingResources.clear();
        var remainingTag = tag.getCompound("remaining_resources");
        for (var blockIdString : remainingTag.getAllKeys()) {
            var block = Utils.registryEntryFromString(BuiltInRegistries.BLOCK, blockIdString);
            if (block == null) continue;
            remainingResources.put(block, remainingTag.getLong(blockIdString));
        }

        minedItems.clear();
        var minedItemsTag = tag.getCompound("mined_items");
        for (var itemIdString : minedItemsTag.getAllKeys()) {
            var item = Utils.registryEntryFromString(BuiltInRegistries.ITEM, itemIdString);
            if (item == null) continue;
            minedItems.put(item, minedItemsTag.getLong(itemIdString));
        }
    }

    public static class PerDepositResourceStat extends Object2LongOpenHashMap<Block> {
        public long ofDeposit(Block block) {
            return super.getLong(block);
        }

        public long ofInnerProcess(InnerProcess ip) {
            return ofDeposit(ip.recipe.getDepositBlock());
        }
    }
}
