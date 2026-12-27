package com.bmaster.createrns.codec.invariants;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.content.deposit.spec.DepositSpec;
import com.bmaster.createrns.content.deposit.worldgen.DepositStructure;
import com.bmaster.createrns.content.deposit.worldgen.ManualDepositPlacement;
import com.bmaster.createrns.content.deposit.worldgen.ManualStructurePlacement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import com.bmaster.createrns.content.deposit.worldgen.PlacementStrategy;
import com.bmaster.createrns.data.deposit.DepositJson;
import com.bmaster.createrns.data.deposit.DepositResources;
import com.bmaster.createrns.util.CodecHelper;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagFile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@GameTestHolder(CreateRNS.ID)
@PrefixGameTestTemplate(false)
public class DepositJsonCodecTest {
    @GameTest(template = "empty16x16")
    public void manualStartsUseExactCentersAndBypassBiomeEligibility(GameTestHelper helper) {
        var end = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(end != null, "Expected the End dimension");
        var generator = end.getChunkSource().getGenerator();
        var json = DepositJson.structure(ResourceOrTagLocation.parse("plains"), PlacementStrategy.DEFAULT,
                -8, -8, List.of(new DepositResources.WeightedTemplate(DepositResources.TEMPLATE_SMALL, 1)),
                ResourceLocation.withDefaultNamespace("empty"));
        var placements = List.of(-1, 0, 31, 32).stream().map(coordinate ->
                new ManualDepositPlacement(coordinate, coordinate, Optional.of(DepositResources.TEMPLATE_LARGE))).toList();
        json.add("manual_placements", ManualDepositPlacement.LIST_CODEC.encodeStart(JsonOps.INSTANCE, placements).getOrThrow(false, helper::fail));
        var structure = CodecHelper.assertParses(helper, DepositStructure.CODEC, CodecHelper.registries(helper),
                json.toString(), "manual test structure");
        var rule = new ManualStructurePlacement(Holder.direct(structure));
        for (var placement : placements) {
            int coordinate = placement.x();
            var chunk = placement.chunkPos();
            helper.assertTrue(rule.isStructureChunk(end.getChunkSource().getGeneratorState(), chunk.x, chunk.z),
                    "Custom placement schedules explicit chunks");
            var start = structure.generate(end.registryAccess(), generator, generator.getBiomeSource(),
                    end.getChunkSource().randomState(), end.getStructureManager(), end.getSeed(), chunk, 0,
                    end, biome -> false);
            helper.assertTrue(start.isValid(), "Native generation bypasses local biome rejection at manual points");
            var bounds = start.getBoundingBox();
            CodecHelper.assertValueEqual(helper, bounds.getCenter().getX(), coordinate, "Exact X center");
            CodecHelper.assertValueEqual(helper, bounds.getCenter().getZ(), coordinate, "Exact Z center");
            CodecHelper.assertValueEqual(helper, start.getChunkPos(), chunk, "Origin chunk contains requested center");
            var size = end.getStructureManager().get(DepositResources.TEMPLATE_LARGE).orElseThrow().getSize();
            CodecHelper.assertValueEqual(helper, bounds.getXSpan() * bounds.getZSpan(), size.getX() * size.getZ(),
                    "Explicit large template overrides small weighted template");
            int surface = generator.getFirstOccupiedHeight(coordinate, coordinate, Heightmap.Types.OCEAN_FLOOR_WG,
                    end, end.getChunkSource().randomState());
            CodecHelper.assertValueEqual(helper, bounds.maxY(), surface - 8, "Height sampled at requested center");
            // A call through either structure set must choose the same manual center and template.
            var repeated = structure.findGenerationPoint(new GenerationContext(end.registryAccess(), generator,
                    generator.getBiomeSource(), end.getChunkSource().randomState(), end.getStructureManager(),
                    end.getSeed(), chunk, end, biome -> false)).orElseThrow();
            CodecHelper.assertValueEqual(helper, repeated.getPiecesBuilder().getBoundingBox(), bounds, "Manual priority is independent of set order");
        }
        var otherChunk = new ChunkPos(3, 0);
        helper.assertFalse(rule.isStructureChunk(end.getChunkSource().getGeneratorState(), otherChunk.x, otherChunk.z),
                "Manual placement does not schedule unlisted chunks");
        var otherContext = new GenerationContext(end.registryAccess(), generator, generator.getBiomeSource(),
                end.getChunkSource().randomState(), end.getStructureManager(), end.getSeed(), otherChunk, end, biome -> false);
        helper.assertTrue(structure.findValidGenerationPoint(otherContext).isEmpty(), "Random generation retains local biome check");

        var set = new StructureSet(Holder.direct(structure), rule);
        var state = ChunkGeneratorStructureState.createForFlat(end.getChunkSource().randomState(), end.getSeed(),
                generator.getBiomeSource(), Stream.of(Holder.direct(set)));
        helper.assertTrue(state.possibleStructureSets().isEmpty(), "Plains-only structure is excluded by the End biome source");
        json.addProperty("biomes", "#minecraft:is_end");
        var endStructure = CodecHelper.assertParses(helper, DepositStructure.CODEC, CodecHelper.registries(helper),
                json.toString(), "End-compatible manual structure");
        var endSet = new StructureSet(Holder.direct(endStructure), new ManualStructurePlacement(Holder.direct(endStructure)));
        var endState = ChunkGeneratorStructureState.createForFlat(end.getChunkSource().randomState(), end.getSeed(),
                generator.getBiomeSource(), Stream.of(Holder.direct(endSet)));
        CodecHelper.assertValueEqual(helper, endState.possibleStructureSets().size(), 1, "Compatible biome source enables manual set");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void manualPlacementCodecRejectsDuplicateChunks(GameTestHelper helper) {
        CodecHelper.assertFails(helper, ManualDepositPlacement.LIST_CODEC, CodecHelper.json(), """
                [
                  {"x":-1,"z":-1},
                  {"x":-16,"z":-16}
                ]
                """, "Duplicate manual deposit chunk");
        var placements = CodecHelper.assertParses(helper, ManualDepositPlacement.LIST_CODEC, CodecHelper.json(), """
                [
                  {"x":-1,"z":-1},
                  {"x":0,"z":0}
                ]
                """, "adjacent manual chunks");
        CodecHelper.assertValueEqual(helper, placements.get(0).chunkPos(), new ChunkPos(-1, -1), "Negative block to chunk conversion");
        helper.assertTrue(ManualDepositPlacement.LIST_CODEC.encodeStart(JsonOps.INSTANCE,
                        List.of(placements.get(0), placements.get(0))).error().isPresent(),
                "Duplicate origin chunks are rejected during encoding as well as decoding");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void structuresSupportScalarAndAsymmetricHeightRanges(GameTestHelper helper) {
        var processorId = ResourceLocation.withDefaultNamespace("empty");
        var templates = List.of(new DepositResources.WeightedTemplate(DepositResources.TEMPLATE_SMALL, 1));
        var biome = ResourceOrTagLocation.parse("plains");
        var scalar = DepositJson.structure(biome, PlacementStrategy.DEFAULT, -8, -8, templates, processorId);
        CodecHelper.assertValueEqual(helper, scalar.get("height").getAsInt(), -8, "scalar height");
        CodecHelper.assertValueEqual(helper, scalar.get("biomes").getAsString(), "minecraft:plains", "direct biome");
        CodecHelper.assertParses(helper, DepositStructure.CODEC, CodecHelper.registries(helper),
                scalar.toString(), "structure with scalar height and direct biome");

        var range = DepositJson.structure(ResourceOrTagLocation.parse("#minecraft:is_nether"),
                PlacementStrategy.NETHER, -17, -2, templates, processorId);
        CodecHelper.assertValueEqual(helper, range.getAsJsonObject("height").get("min").getAsInt(), -17, "minimum height");
        CodecHelper.assertValueEqual(helper, range.getAsJsonObject("height").get("max").getAsInt(), -2, "maximum height");
        CodecHelper.assertParses(helper, DepositStructure.CODEC, CodecHelper.registries(helper),
                range.toString(), "structure with asymmetric height range and biome tag");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void defaultPlacementUsesIslandSurfaceAndSkipsVoid(GameTestHelper helper) {
        var end = helper.getLevel().getServer().getLevel(Level.END);
        helper.assertTrue(end != null, "Expected the End dimension");
        var generator = end.getChunkSource().getGenerator();
        var randomState = end.getChunkSource().randomState();
        // The central island surrounds the origin. The gap before the outer islands includes x = 512.
        var island = new GenerationContext(end.registryAccess(), generator, generator.getBiomeSource(), randomState,
                end.getStructureManager(), end.getSeed(), new ChunkPos(0, 0), end, biome -> true);
        var voidGap = new GenerationContext(end.registryAccess(), generator, generator.getBiomeSource(), randomState,
                end.getStructureManager(), end.getSeed(), new ChunkPos(32, 0), end, biome -> true);
        for (int offset : List.of(-8, 0, 4)) {
            var json = DepositJson.structure(ResourceOrTagLocation.parse("#minecraft:is_end"), PlacementStrategy.DEFAULT,
                    offset, offset, List.of(new DepositResources.WeightedTemplate(DepositResources.TEMPLATE_SMALL, 1)),
                    ResourceLocation.withDefaultNamespace("empty"));
            var structure = CodecHelper.assertParses(helper, DepositStructure.CODEC, CodecHelper.registries(helper),
                    json.toString(), "End deposit structure");
            var bounds = structure.findGenerationPoint(island).orElseThrow().getPiecesBuilder().getBoundingBox();
            var center = bounds.getCenter();
            int firstFreeY = generator.getFirstFreeHeight(center.getX(), center.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                    end, randomState);
            CodecHelper.assertValueEqual(helper, bounds.maxY(), firstFreeY - 1 + offset, "Top of deposit at offset " + offset);
            helper.assertTrue(structure.findGenerationPoint(voidGap).isEmpty(), "Void rejects offset " + offset);
        }
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void specsPreserveFallbackOrderAndScannability(GameTestHelper helper) {
        var scannerIcons = List.of(ResourceOrTagLocation.parse("#coals"), ResourceOrTagLocation.parse("coal"));
        var mapIcons = List.of(ResourceOrTagLocation.parse("compass"));
        var structureId = CreateRNS.asResource("deposit_iron");
        var json = DepositJson.spec(structureId, Level.NETHER.location(), scannerIcons, mapIcons, false);
        CodecHelper.assertValueEqual(helper, json.getAsJsonArray("scanner_icon_item").get(0).getAsString(),
                "#minecraft:coals", "first scanner fallback");
        CodecHelper.assertValueEqual(helper, json.getAsJsonArray("scanner_icon_item").get(1).getAsString(),
                "minecraft:coal", "second scanner fallback");
        CodecHelper.assertValueEqual(helper, json.get("map_icon_item").getAsString(), "minecraft:compass", "scalar map icon");
        var spec = CodecHelper.assertParses(helper, DepositSpec.CODEC, CodecHelper.registries(helper),
                json.toString(), "deposit spec");
        helper.assertFalse(spec.scannable, "Explicit false scannability must survive decoding");
        CodecHelper.assertValueEqual(helper, spec.dimension, Level.NETHER, "spec dimension");
        var overworld = DepositJson.spec(structureId, Level.OVERWORLD.location(), scannerIcons, mapIcons, true);
        helper.assertFalse(overworld.has("dimension"), "Default dimension should be omitted");
        helper.assertTrue(CodecHelper.assertParses(helper, DepositSpec.CODEC, CodecHelper.json(),
                overworld.toString(), "overworld spec").scannable, "Scannability should be enabled");
        helper.succeed();
    }

    @GameTest(template = "empty16x16")
    public void processorsStructureSetsAndTagsDecode(GameTestHelper helper) {
        var processor = DepositJson.processorList(ResourceLocation.withDefaultNamespace("end_stone"),
                ResourceLocation.withDefaultNamespace("iron_block"));
        CodecHelper.assertParses(helper, StructureProcessorType.LIST_CODEC, CodecHelper.registries(helper),
                processor.toString(), "deposit processor list");

        var structures = List.of(new DepositResources.WeightedStructure(CreateRNS.asResource("deposit_iron"), 7));
        var structureSet = DepositJson.structureSet(structures, 8, 16, 12345);
        CodecHelper.assertParses(helper, StructureSet.DIRECT_CODEC, CodecHelper.registries(helper),
                structureSet.toString(), "deposit structure set");
        CodecHelper.assertValueEqual(helper, structureSet.getAsJsonArray("structures").get(0).getAsJsonObject()
                .get("weight").getAsInt(), 7, "structure weight");
        var emptySet = DepositJson.structureSet(List.of(), 8, 16, 12345);
        CodecHelper.assertValueEqual(helper, emptySet.getAsJsonArray("structures").size(), 0, "disabled structure set");

        var tag = DepositJson.tag(List.of(ResourceOrTagLocation.parse("plains"),
                ResourceOrTagLocation.parse("#is_forest")), false);
        var parsedTag = CodecHelper.assertParses(helper, TagFile.CODEC, CodecHelper.json(),
                tag.toString(), "mixed resource/tag entries");
        helper.assertFalse(parsedTag.replace(), "Tag should append by default");
        var disabledTag = DepositJson.tag(List.of(), true);
        var parsedDisabled = CodecHelper.assertParses(helper, TagFile.CODEC, CodecHelper.json(),
                disabledTag.toString(), "disabled tag");
        helper.assertTrue(parsedDisabled.replace(), "Disabled tag must replace previous entries");
        helper.assertTrue(parsedDisabled.entries().isEmpty(), "Disabled tag must be empty");
        helper.succeed();
    }
}
