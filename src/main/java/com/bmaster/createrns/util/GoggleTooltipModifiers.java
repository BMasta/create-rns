package com.bmaster.createrns.util;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.mining.IHaveAdaptiveGoggleInformation.Context;
import com.bmaster.createrns.content.deposit.mining.IMinerHolderBE;
import com.bmaster.createrns.content.deposit.mining.MiningProcess;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.infrastructure.ServerConfig;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.foundation.utility.CreateLang;
import net.minecraft.ChatFormatting;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.fluids.FluidStack;

import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class GoggleTooltipModifiers {
     private static final int TICKS_PER_RATES_UPDATE = 20;
     private static long lastRatesUpdateTime = 0;
     private static @Nullable WeakReference<MiningProcess> ratesOwningProcess = null;
     private static @Nullable LinkedHashMap<Resource, Float> cachedRates = null;

    public static boolean addUsesToGoggleTooltip(Context c, List<Component> tooltip) {
        if (ServerConfig.INFINITE_DEPOSITS.get()) return false;
        if (!(c.target() instanceof IMinerHolderBE holder)) return false;
        var miner = holder.getMiner();
        var process = miner.getProcess();
        var stats = miner.getStats();
        var claimedBlocks = miner.getClaimedDepositBlocks();
        if (process == null || claimedBlocks == null || claimedBlocks.isEmpty()) return false;

        if (!c.isFirstSection()) {
            CreateRNS.lang().space().forGoggles(tooltip);
        }
        CreateRNS.lang().translate("mining.tooltip.remaining_deposit_uses").forGoggles(tooltip);

        stats.remainingResources.object2LongEntrySet().stream().sorted((a, b) -> {
                    var au = (a.getLongValue() == 0) ? Long.MAX_VALUE : a.getLongValue();
                    var bu = (b.getLongValue() == 0) ? Long.MAX_VALUE : b.getLongValue();
                    // First sort by remaining uses
                    if (au != bu) return -Long.compare(au, bu);
                    // Then by deposit block id
                    return a.getKey().getDescriptionId().compareToIgnoreCase(b.getKey().getDescriptionId());
                })
                .forEachOrdered(e -> {
                    var usesComp = (e.getLongValue() > 0)
                            ? Component.literal(Long.toString(e.getLongValue()))
                            : CreateRNS.translatable("mining.infinite");
                    CreateRNS.lang()
                            .add(e.getKey().getName()
                                    .append(": ")
                                    .withStyle(ChatFormatting.GRAY))
                            .add(usesComp
                                    .withStyle(ChatFormatting.GREEN))
                            .forGoggles(tooltip, 1);
                });
        return true;
    }

    public static boolean addRatesToGoggleTooltip(Context c, List<Component> tooltip) {
        var be = c.target();
        if (!(be instanceof IMinerHolderBE holder)) return false;
        var miner = holder.getMiner();
        var process = miner.getProcess();
        if (process == null || !miner.isMining()) return false;

        var time = process.level.getGameTime();
        var delta = time - lastRatesUpdateTime;
        if (ratesOwningProcess == null || process != ratesOwningProcess.get() || cachedRates == null ||
                delta < 0 || delta >= TICKS_PER_RATES_UPDATE) {
            lastRatesUpdateTime = time;
            cachedRates = miner.getStats().getEstimatedRates(process, miner.getCurrentProgressIncrement());
            ratesOwningProcess = new WeakReference<>(process);
        }

        if (c.isFirstSection()) {
            CreateRNS.lang().translate("mining.tooltip.estimated_rates").forGoggles(tooltip);
        } else {
            // Newline between sections
            CreateRNS.lang().space().forGoggles(tooltip);
        }

        for (var e : cachedRates.entrySet()) {
            var resource = e.getKey();
            var name = resource.map(Item::getDescription, fluid -> new FluidStack(fluid, 1).getHoverName());
            String rateKey = resource.isFluid() ? "mining.fluid_per_hour" : "mining.per_hour";
            CreateRNS.lang()
                    .add(name.copy()
                            .append(": ")
                            .withStyle(ChatFormatting.GRAY))
                    .add(CreateRNS.translatable(rateKey, String.format(Locale.ROOT, "%.1f", e.getValue()))
                            .withStyle(ChatFormatting.GREEN))
                    .forGoggles(tooltip, 1);
        }

        return true;
    }

    public static boolean addMinerInfoToGoggleTooltip(Context c, List<Component> tooltip) {
        if (!(c.target() instanceof IMinerHolderBE holder)) return false;
        var miner = holder.getMiner();
        var process = miner.getProcess();
        var spec = miner.getSpec();
        if (process == null || spec == null) return false;
        var stats = miner.getStats();
        var claimed = miner.getClaimedDepositBlocks();
        var claimedCount = (claimed != null) ? claimed.size() : 0;

        if (c.isFirstSection()) {
            CreateRNS.lang()
                    .translate("mining.tooltip.info")
                    .forGoggles(tooltip);
        } else {
            // Newline between sections
            CreateRNS.lang().space().forGoggles(tooltip);
        }

        // Add claimed blocks
        CreateRNS.lang()
                .translate("mining.tooltip.claimed_blocks",
                        Component.literal(claimedCount + "").withStyle(ChatFormatting.GREEN))
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        // Add mining area
        CreateRNS.lang()
                .translate("mining.tooltip.area", CreateRNS.translatable("mining.area",
                                spec.miningDimensions().radius() * 2 + 1, spec.miningDimensions().length())
                        .withStyle(ChatFormatting.GREEN))
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        // Add active CRSes
        boolean lineAdded = false;
        var activeCRSes = stats.getActiveCRSes(process);
        for (var crs : activeCRSes) {
            var comp = CatalystRequirementSet.getNameComponent(activeCRSes, crs);
            if (comp != null) {
                if (!lineAdded) {
                    CreateRNS.lang().space().forGoggles(tooltip);
                    lineAdded = true;
                }
                CreateRNS.lang().add(comp).forGoggles(tooltip);
            }
        }

        return true;
    }

    public static boolean addKineticsToGoggleTooltip(Context c, List<Component> tooltip) {
        var be = c.target();
        if (!(be instanceof KineticBlockEntity kbe)) return false;
        float stressAtBase = 0f;
        if (IRotate.StressImpact.isEnabled()) stressAtBase = kbe.calculateStressApplied();
        if (Mth.equal(stressAtBase, 0)) return false;

        if (c.isFirstSection()) {
            CreateLang.translate("gui.goggles.kinetic_stats").forGoggles(tooltip);
        } else {
            // Newline between sections
            CreateRNS.lang().space().forGoggles(tooltip);
        }

        CreateLang.translate("tooltip.stressImpact")
                .style(ChatFormatting.GRAY)
                .forGoggles(tooltip);

        float stressTotal = stressAtBase * Math.abs(kbe.getTheoreticalSpeed());

        CreateLang.number(stressTotal)
                .translate("generic.unit.stress")
                .style(ChatFormatting.AQUA)
                .space()
                .add(CreateLang.translate("gui.goggles.at_current_speed")
                        .style(ChatFormatting.DARK_GRAY))
                .forGoggles(tooltip, 1);

        return true;
    }
}
