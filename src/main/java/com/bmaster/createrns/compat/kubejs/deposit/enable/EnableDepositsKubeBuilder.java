package com.bmaster.createrns.compat.kubejs.deposit.enable;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSPacks;
import com.bmaster.createrns.compat.kubejs.deposit.enable.EnableDepositsKubeEvent.AvailableStructure;
import com.bmaster.createrns.compat.kubejs.util.JSMethod;
import com.bmaster.createrns.compat.kubejs.util.StartupKubeBuilder;
import com.bmaster.createrns.content.deposit.worldgen.ManualDepositPlacement;
import com.bmaster.createrns.content.deposit.worldgen.PlacementStrategy;
import com.bmaster.createrns.data.deposit.DepositResources;
import com.bmaster.createrns.data.pack.DynamicDatapackContent;
import com.bmaster.createrns.util.Utils;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class EnableDepositsKubeBuilder extends StartupKubeBuilder {
    private static final int MAX_PLACEMENT_DISTANCE = 4096;
    private static final String LEGACY_DEPOSIT_WARNING =
            "rnsEnableDeposits: deposit(...) without a callback is deprecated. Use deposit('%s', %s) instead.";

    final ResourceKey<Level> dimension;
    private final ResourceLocation id;
    private final Supplier<Map<ResourceLocation, AvailableStructure>> availableStructures;
    private final Map<ResourceLocation, SelectedStructure> selectedStructures = new LinkedHashMap<>();
    private final LinkedHashSet<ResourceOrTagLocation> biomes = new LinkedHashSet<>();
    private Integer separation;
    private Integer spacing;
    private Integer salt;

    private @Nullable PlacementStrategy explicitStrategy;
    private @Nullable String jeiTitle;

    EnableDepositsKubeBuilder(ResourceKey<Level> dimension,
                              Supplier<Map<ResourceLocation, AvailableStructure>> availableStructures) {
        super("rnsEnableDeposits", "overworld|nether|end|dimension");
        this.dimension = dimension;
        this.id = DepositResources.structureSetId(CreateRNS.ID, dimension);
        this.availableStructures = availableStructures;
    }

    @JSMethod
    public EnableDepositsKubeBuilder jeiMiningTitle(String title) {
        jeiTitle = title;
        return this;
    }

    @Info("""
            Adds a biome or biome tag in which a deposit may generate.
            Can be called multiple times to specify more biomes.
            Make sure to include the biomes that exist ONLY in this dimension.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder biome(String biomeOrTagId) {
        var selector = Utils.parseBiome(biomeOrTagId);
        if (selector.isTag() && selector.id().equals(DepositResources.biomeTagId(CreateRNS.ID, dimension))) {
            error("Deposit biome tag cannot include itself: " + selector, true);
            return this;
        }
        biomes.add(selector);
        return this;
    }

    /**
     * @deprecated Use {@link #deposit(String, Consumer)} with {@code d => d.enableWorldgen()}.
     */
    @Deprecated
    @Info("""
            Deprecated: use deposit(structureId, d => d.enableWorldgen()).
            Makes a deposit scannable and enables worldgen. If a built-in deposit is not selected
            with this method, its deposit block will also be disabled.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder deposit(String structureId) {
        return deposit(structureId, null, true);
    }

    /// @deprecated Use {@link #deposit(String, Consumer)} with {@code d => d.enableWorldgen(weight)}.
    @Deprecated
    @Info("""
            Deprecated: use deposit(structureId, d => d.enableWorldgen(weight)).
            Makes a deposit scannable and enables worldgen. If a built-in deposit is not selected
            with this method, its deposit block will also be disabled.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder deposit(String structureId, int weight) {
        return deposit(structureId, weight, true);
    }

    /// @deprecated Use {@link #deposit(String, Consumer)} with {@code d => d.enableWorldgen()} or {@code d => {}}.
    @Deprecated
    @Info("""
            Deprecated: use deposit(structureId, d => d.enableWorldgen()) or deposit(structureId, d => {}).
            Makes a deposit scannable and optionally enables worldgen. If a built-in deposit is not selected
            with this method, its deposit block will also be disabled.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder deposit(String structureId, boolean enableWorldgen) {
        return deposit(structureId, null, enableWorldgen);
    }

    /// @deprecated Use {@link #deposit(String, Consumer)} with {@code d => d.enableWorldgen(weight)} or {@code d => {}}.
    @Deprecated
    @Info("""
            Deprecated: use deposit(structureId, d => d.enableWorldgen(weight)) or deposit(structureId, d => {}).
            Makes a deposit scannable and optionally enables worldgen. If a built-in deposit is not selected
            with this method, its deposit block will also be disabled.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder deposit(String structureId, @Nullable Integer weight, boolean enableWorldgen) {
        var callback = "d => {}";
        if (enableWorldgen) {
            callback = weight == null ? "d => d.enableWorldgen()" : "d => d.enableWorldgen(" + weight + ")";
        }
        warn(LEGACY_DEPOSIT_WARNING.formatted(structureId, callback));

        if (weight != null && weight <= 0) {
            error("Structure set weight must be positive", true);
            return this;
        }

        var id = ResourceLocation.parse(structureId);
        if (selectedStructures.containsKey(id)) {
            error("Deposit structure already selected in structure set " + this.id + ": " + structureId, true);
            return this;
        }
        selectedStructures.put(id, new SelectedStructure(id, weight, enableWorldgen));
        return this;
    }

    @Info("""
            Makes a deposit scannable and allows further configuration. If a built-in deposit is not selected
            with this method, its deposit block will also be disabled.
            """)
    @JSMethod
    public EnableDepositsKubeBuilder deposit(String structureId, Consumer<DepositGenerationKubeBuilder> configure) {
        var id = ResourceLocation.parse(structureId);
        if (selectedStructures.containsKey(id)) {
            error("Deposit structure already selected in structure set " + this.id + ": " + structureId, true);
            return this;
        }
        var builder = new DepositGenerationKubeBuilder();
        configure.accept(builder);
        if (!builder.isValid()) {
            invalidate();
            return this;
        }
        var selection = new SelectedStructure(id, builder.weight(), builder.worldgen());
        selection.placements = builder.placements();
        selectedStructures.put(id, selection);
        return this;
    }

    @Info("Sets the average distance between deposits in chunks.")
    @JSMethod
    public EnableDepositsKubeBuilder spacing(int value) {
        if (value <= 0 || value > MAX_PLACEMENT_DISTANCE) {
            error("Structure set spacing must be between 1 and " + MAX_PLACEMENT_DISTANCE, true);
            return this;
        }

        spacing = value;
        return this;
    }

    @Info("Sets the minimum distance between deposits in chunks.")
    @JSMethod
    public EnableDepositsKubeBuilder separation(int value) {
        if (value < 0 || value > MAX_PLACEMENT_DISTANCE) {
            error("Structure set separation must be between 0 and " + MAX_PLACEMENT_DISTANCE, true);
            return this;
        }

        separation = value;
        return this;
    }

    @Info("Sets a seed for the random spread of deposits across the world")
    @JSMethod
    public EnableDepositsKubeBuilder salt(int value) {
        if (value < 0) {
            error("Structure set salt must be non-negative", true);
            return this;
        }
        salt = value;
        return this;
    }

    public ResourceLocation id() {
        return id;
    }

    public void gatherResources(DepositResources resources) {
        if (!isValid()) return;
        for (var selected : selectedStructures()) {
            if (selected.placements.isEmpty()) continue;
            resources.manualPlacements.put(selected.id, selected.placements);
            // Built-ins otherwise remain in the lower-priority dynamic pack. Emit an override only when needed.
            if (resources.structures.stream().anyMatch(structure -> structure.id().equals(selected.id))) continue;
            var builtin = DynamicDatapackContent.RESOURCES;
            var structure = builtin.structures.stream().filter(entry -> entry.id().equals(selected.id))
                    .findFirst().orElseThrow();
            resources.structures.add(structure);
            var processor = builtin.getProcessor(structure.processorId());
            if (!resources.processors.contains(processor)) resources.processors.add(processor);
        }
        if (!biomes.isEmpty()) {
            resources.biomeSelectorTags.add(new DepositResources.BiomeSelectorTag(
                    DepositResources.biomeTagId(CreateRNS.ID, dimension), List.copyOf(biomes), true));
        }
        boolean nether = dimension.equals(Level.NETHER);
        var structures = worldgenStructures().stream()
                .map(entry -> new DepositResources.WeightedStructure(entry.id(), entry.resolvedWeight())).toList();
        resources.structureSets.add(new DepositResources.StructureSet(id, structures,
                resolvedSpacing(nether ? RNSPacks.DEFAULT_NETHER_SPACING : RNSPacks.DEFAULT_SPACING),
                resolvedSeparation(nether ? RNSPacks.DEFAULT_NETHER_SEPARATION : RNSPacks.DEFAULT_SEPARATION),
                resolvedSalt(RNSPacks.defaultSalt(dimension))));
        if (jeiTitle != null) {
            var category = DepositResources.miningCategoryId(dimension);
            resources.langEntries.add(new DepositResources.LangEntry(CreateRNS.ID,
                    CreateRNS.ID + ".jei.title." + category.getPath(), jeiTitle));
        }
    }

    public List<SelectedStructure> selectedStructures() {
        return selectedStructures.values().stream().filter(entry -> entry.valid).toList();
    }

    public List<SelectedStructure> worldgenStructures() {
        var structures = new ArrayList<SelectedStructure>();

        for (var entry : selectedStructures.values()) {
            if (!entry.valid || !entry.enableWorldgen() || !entry.validWeight) continue;
            structures.add(entry);
        }

        return structures;
    }

    public int resolvedSeparation(int defaultValue) {
        return separation != null ? separation : defaultValue;
    }

    public int resolvedSpacing(int defaultValue) {
        return spacing != null ? spacing : defaultValue;
    }

    public int resolvedSalt(int defaultValue) {
        return salt != null ? salt : defaultValue;
    }

    @Override
    protected void assertValid() {
        boolean nether = dimension.equals(Level.NETHER);
        int effectiveSpacing = resolvedSpacing(nether ? RNSPacks.DEFAULT_NETHER_SPACING : RNSPacks.DEFAULT_SPACING);
        int effectiveSeparation = resolvedSeparation(nether ? RNSPacks.DEFAULT_NETHER_SEPARATION : RNSPacks.DEFAULT_SEPARATION);
        if (effectiveSpacing <= effectiveSeparation) {
            error("Structure set spacing must be greater than separation", true);
        }
        var available = availableStructures.get();
        for (var selected : selectedStructures.values()) {
            var structure = available.get(selected.id);
            if (structure == null) {
                error("Unknown deposit structure: " + selected.id, true);
                selected.valid = false;
                continue;
            }
            var builtInDimension = structure.builtInDimension();
            if (builtInDimension != null && !dimension.equals(builtInDimension)) {
                error("Built-in deposit structure " + selected.id + " belongs to " + builtInDimension.location()
                        + " and cannot be selected in structure set " + id, true);
                selected.valid = false;
                continue;
            }
            if (structure.valid() && !structure.hasBiome() && biomes.isEmpty()
                    && !nether && !dimension.equals(Level.OVERWORLD) && !dimension.equals(Level.END)) {
                error("Deposit structure " + selected.id + " must specify a biome for dimension "
                        + dimension.location() + " on the structure or the dimension selection", false);
                selected.valid = false;
                continue;
            }
            selected.valid = structure.valid();
            selected.defaultWeight = structure.weight();
            selected.validWeight = selected.overriddenWeight != null || selected.defaultWeight != null;
            if (selected.valid && selected.enableWorldgen && !selected.validWeight) {
                error("Structure '" + selected.id + "' does not have an assigned weight", false);
            }
        }
    }

    void setPlacementStrategy(PlacementStrategy strategy) {
        if (explicitStrategy != null && explicitStrategy != strategy) {
            error("Conflicting placement strategies for dimension " + dimension.location(), true);
            return;
        }
        explicitStrategy = strategy;
    }

    PlacementStrategy placementStrategy() {
        return explicitStrategy != null ? explicitStrategy : DepositResources.defaultPlacementStrategy(dimension);
    }

    public static class SelectedStructure {
        private final ResourceLocation id;
        private final Integer overriddenWeight;
        private final boolean enableWorldgen;
        private Integer defaultWeight;
        private List<ManualDepositPlacement> placements = List.of();
        private boolean valid = true;
        private boolean validWeight;

        private SelectedStructure(
                ResourceLocation id, @Nullable Integer overriddenWeight, boolean enableWorldgen
        ) {
            this.id = id;
            this.overriddenWeight = overriddenWeight;
            this.enableWorldgen = enableWorldgen;
        }

        public ResourceLocation id() {
            return id;
        }

        public boolean enableWorldgen() {
            return enableWorldgen;
        }

        public int resolvedWeight() {
            if (overriddenWeight == null && defaultWeight == null) {
                throw new IllegalStateException("Structure '" + id + "' does not have an assigned weight");
            }

            return overriddenWeight != null ? overriddenWeight : defaultWeight;
        }
    }
}
