package com.bmaster.createrns.content.deposit.worldgen;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSStructures;
import com.bmaster.createrns.util.codec.Range;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class DepositStructure extends Structure {
    public static final MapCodec<DepositStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                    RegistryCodecs.homogeneousList(Registries.BIOME).fieldOf("biomes")
                            .forGetter(s -> s.biomes),
                    WeightedStructure.LIST_CODEC.fieldOf("structures")
                            .forGetter(s -> s.structures),
                    PlacementStrategy.CODEC.fieldOf("placement_strategy")
                            .forGetter(s -> s.placementStrategy),
                    Range.FLEXIBLE_CODEC.fieldOf("height")
                            .forGetter(s -> s.height),
                    ManualDepositPlacement.LIST_CODEC.optionalFieldOf("manual_placements", List.of())
                            .forGetter(s -> s.manualPlacements)
            )
            .apply(i, DepositStructure::new));

    private static final int STRUCTURE_REFERENCE_RADIUS = 8;
    private static float elapsedCounter = 0;

    private final HolderSet<Biome> biomes;
    private final List<WeightedStructure> structures;
    private final PlacementStrategy placementStrategy;
    private final Range height;
    private final List<ManualDepositPlacement> manualPlacements;
    private final Map<ChunkPos, ManualDepositPlacement> manualPlacementsByChunk;

    private DepositStructure(HolderSet<Biome> biomes, List<WeightedStructure> structures,
            PlacementStrategy placementStrategy, Range height, List<ManualDepositPlacement> manualPlacements
    ) {
        super(createSettings(biomes));
        this.biomes = biomes;
        this.structures = structures;
        this.placementStrategy = placementStrategy;
        this.height = height;
        this.manualPlacements = List.copyOf(manualPlacements);
        this.manualPlacementsByChunk = manualPlacements.stream().collect(Collectors.toUnmodifiableMap(
                ManualDepositPlacement::chunkPos, Function.identity()));
    }

    public List<ManualDepositPlacement> manualPlacements() {
        return manualPlacements;
    }

    public @Nullable ManualDepositPlacement manualPlacement(ChunkPos chunk) {
        return manualPlacementsByChunk.get(chunk);
    }

    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
        // The generator's possible-biome filter still scopes the set. Explicit locations bypass the local biome check.
        if (manualPlacement(context.chunkPos()) != null) return findGenerationPoint(context);
        return super.findValidGenerationPoint(context);
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        // Both manual and random sets must resolve this chunk to the same explicit center and template.
        return findGenerationPoint(context, manualPlacement(context.chunkPos()));
    }

    private Optional<GenerationStub> findGenerationPoint(
            GenerationContext context, @Nullable ManualDepositPlacement manual
    ) {
        var chunkPos = context.chunkPos();
        CreateRNS.LOGGER.trace("Finding structure at {}", chunkPos);
        long swStart = System.nanoTime();

        // Pick random structure rotation
        var rotation = Rotation.getRandom(context.random());

        // Pick random structure according to specified weights
        var structure = WeightedStructure.pick(context.random(), structures);
        var templateId = manual == null ? structure.id() : manual.template().orElse(structure.id());
        if (manual != null && context.structureTemplateManager().get(templateId).isEmpty()) {
            CreateRNS.LOGGER.warn("Missing template {} for manual deposit at {},{}", templateId, manual.x(), manual.z());
            return Optional.empty();
        }

        // Create a single-pool element
        var element = StructurePoolElement.single(templateId.toString(), structure.processor())
                .apply(StructureTemplatePool.Projection.RIGID);

        // Determine start position
        var worldgenContext = new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor());
        var yOffset = placementStrategy.sampleYOffset(height, context.random(), worldgenContext);

        // Create structure piece
        var piece = createPiece(context, chunkPos, element, rotation, yOffset, manual);
        if (piece == null) {
            if (manual != null) {
                CreateRNS.LOGGER.warn("Cannot place manual deposit at {},{}: unsuitable terrain or template bounds",
                        manual.x(), manual.z());
            }
            float delta = ((int) ((System.nanoTime() - swStart) / 10_000.0)) / 100f;
            elapsedCounter += delta;
            CreateRNS.LOGGER.trace("  -> rejected ({} ms | total {} ms)",
                    ((int) (delta / 10_000.0)) / 100f,
                    ((int) (elapsedCounter / 10_000.0)) / 100f);
            return Optional.empty();
        }

        // Determine representative structure position
        var boundingBox = piece.getBoundingBox();
        var center = boundingBox.getCenter();
        var representativePos = new BlockPos(center.getX(), boundingBox.minY(), center.getZ());

        long delta = System.nanoTime() - swStart;
        elapsedCounter += delta;
        CreateRNS.LOGGER.trace("  -> accepted ({} ms | total {} ms)",
                ((int) (delta / 10_000.0)) / 100f,
                ((int) (elapsedCounter / 10_000.0)) / 100f);
        return Optional.of(new GenerationStub(representativePos, builder -> builder.addPiece(piece)));
    }

    @Override
    public StructureType<?> type() {
        return RNSStructures.DEPOSIT.get();
    }

    private static StructureSettings createSettings(HolderSet<Biome> biomes) {
        return new StructureSettings.Builder(biomes)
                .spawnOverrides(Map.of())
                .generationStep(GenerationStep.Decoration.STRONGHOLDS)
                .terrainAdapation(TerrainAdjustment.NONE)
                .build();
    }

    private @Nullable PoolElementStructurePiece createPiece(
            GenerationContext context, ChunkPos chunkPos, StructurePoolElement element,
            Rotation rotation, int yOffset, @Nullable ManualDepositPlacement manual
    ) {
        var startPos = new BlockPos(chunkPos.getMinBlockX(), 0, chunkPos.getMinBlockZ());
        var boundingBox = element.getBoundingBox(context.structureTemplateManager(), startPos, rotation);
        var piece = new PoolElementStructurePiece(context.structureTemplateManager(), element, startPos,
                0, rotation, boundingBox, LiquidSettings.APPLY_WATERLOGGING);

        if (manual != null) {
            var center = boundingBox.getCenter();
            piece.move(manual.x() - center.getX(), 0, manual.z() - center.getZ());
            // Larger templates would extend beyond Minecraft's structure-reference search area.
            var minChunk = new ChunkPos(new BlockPos(boundingBox.minX(), 0, boundingBox.minZ()));
            var maxChunk = new ChunkPos(new BlockPos(boundingBox.maxX(), 0, boundingBox.maxZ()));
            if (minChunk.getChessboardDistance(chunkPos) > STRUCTURE_REFERENCE_RADIUS
                    || maxChunk.getChessboardDistance(chunkPos) > STRUCTURE_REFERENCE_RADIUS) return null;
        }

        var targetY = placementStrategy.getPlacementBottomY(context, piece, yOffset);
        if (targetY.isEmpty()) return null;

        var offsetY = targetY.getAsInt() - (boundingBox.minY());
        piece.move(0, offsetY, 0);
        if (manual != null && (boundingBox.minY() < context.heightAccessor().getMinBuildHeight()
                || boundingBox.maxY() >= context.heightAccessor().getMaxBuildHeight())) return null;
        return piece;
    }

}
