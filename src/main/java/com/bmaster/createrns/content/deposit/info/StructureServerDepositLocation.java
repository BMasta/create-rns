package com.bmaster.createrns.content.deposit.info;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSPacks;
import com.bmaster.createrns.content.deposit.scanning.DepositScannerLocateContext;
import com.bmaster.createrns.content.deposit.scanning.DepositScannerLocateContext.DepositCandidateFilter;
import com.bmaster.createrns.content.deposit.worldgen.DepositStructure;
import com.bmaster.createrns.content.deposit.worldgen.ManualStructurePlacement;
import com.bmaster.createrns.mixin.ChunkMapAccessor;
import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class StructureServerDepositLocation extends ServerDepositLocation {
    public static boolean hasStructureAtChunk(ServerLevel sl, ResourceKey<Structure> depKey, ChunkPos pos) {
        var chunkAccess = sl.getChunk(pos.x, pos.z, ChunkStatus.STRUCTURE_STARTS);
        var structure = sl.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(depKey);
        var start = sl.structureManager().getStartForStructure(SectionPos.bottomOf(chunkAccess), structure, chunkAccess);
        return start != null && start.isValid();
    }

    public static boolean isStructureAtChunkFound(ServerLevel sl, ResourceKey<Structure> depKey, ChunkPos pos) {
        var depData = IDepositIndex.get(sl);
        return depData.foundDeposits.stream()
                .anyMatch(dl -> dl instanceof StructureServerDepositLocation
                        && dl.getKey().equals(depKey)
                        && dl.getOrigin().equals(pos));
    }

    public static @Nullable StructureServerDepositLocation getNearestStructure(
            ServerLevel sl, Either<ResourceKey<Structure>, TagKey<Structure>> depResOrTag, BlockPos pos,
            boolean allowFound, int searchRadiusChunks
    ) {
        var res = depResOrTag.left().orElse(null);
        var tag = depResOrTag.right().orElse(null);
        assert res != null || tag != null;
        if (res != null) return getNearestStructure(sl, res, pos, allowFound, searchRadiusChunks);
        return getNearestStructure(sl, tag, pos, allowFound, searchRadiusChunks);
    }

    /// Find nearest structure using a structure key (single structure)
    public static @Nullable StructureServerDepositLocation getNearestStructure(
            ServerLevel sl, ResourceKey<Structure> depKey, BlockPos pos, boolean allowFound, int searchRadiusChunks
    ) {
        var gen = sl.getChunkSource().getGenerator();
        var searchRadiusRegions = Mth.positiveCeilDiv(searchRadiusChunks, getSpacing(sl, depKey));
        var targetStructure = sl.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(depKey);
        DepositCandidateFilter ignoreFilter = (level, structure, chunkPos) ->
                !allowFound && structure == targetStructure.value() && isStructureAtChunkFound(sl, depKey, chunkPos);

        Pair<BlockPos, Holder<Structure>> hit;
        if (allowFound) {
            hit = gen.findNearestMapStructure(sl, HolderSet.direct(targetStructure), pos, searchRadiusRegions, false);
        } else {
            // The thread-local context within this scope is used by a mixin to filter out found deposits
            try (var ignored = DepositScannerLocateContext.push(ignoreFilter)) {
                hit = gen.findNearestMapStructure(sl, HolderSet.direct(targetStructure), pos, searchRadiusRegions, false);
            }
        }

        var nearest = hit != null ? new StructureServerDepositLocation(sl, depKey, new ChunkPos(hit.getFirst())) : null;
        var manual = getNearestManual(sl, HolderSet.direct(targetStructure), pos, allowFound, searchRadiusChunks);
        if (nearest != null) nearest.computePreciseLocation();
        if (manual == null) return nearest;
        if (nearest == null) return manual;
        return manual.getLocation().distSqr(pos) < nearest.getLocation().distSqr(pos) ? manual : nearest;
    }

    /// Find nearest structure using a tag
    public static @Nullable StructureServerDepositLocation getNearestStructure(
            ServerLevel sl, TagKey<Structure> depTag, BlockPos pos, boolean allowFound, int searchRadiusChunks
    ) {
        var lookup = sl.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        var reg = sl.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var namedDepHS = lookup.get(depTag).orElse(null);
        if (namedDepHS == null) return null;

        var gen = sl.getChunkSource().getGenerator();
        var searchRadiusRegions = Mth.positiveCeilDiv(searchRadiusChunks, getSpacing(sl, depTag));
        DepositCandidateFilter ignoreFilter = (level, structure, chunkPos) -> {
            if (allowFound) return false;
            for (var h : namedDepHS) {
                var s = h.get();
                var hKey = reg.getResourceKey(s).orElse(null);
                if (hKey == null) continue;
                if (structure == h.value() && isStructureAtChunkFound(sl, hKey, chunkPos)) return true;
            }
            return false;
        };

        Pair<BlockPos, Holder<Structure>> hit;
        if (allowFound) {
            hit = gen.findNearestMapStructure(sl, namedDepHS, pos, searchRadiusRegions, false);
        } else {
            // The thread-local context within this scope is used by a mixin to filter out found deposits
            try (var ignored = DepositScannerLocateContext.push(ignoreFilter)) {
                hit = gen.findNearestMapStructure(sl, namedDepHS, pos, searchRadiusRegions, false);
            }
        }

        var depKey = hit == null ? null : hit.getSecond().unwrapKey().orElse(null);
        var nearest = depKey == null ? null : new StructureServerDepositLocation(sl, depKey, new ChunkPos(hit.getFirst()));
        var manual = getNearestManual(sl, namedDepHS, pos, allowFound, searchRadiusChunks);
        if (nearest != null) nearest.computePreciseLocation();
        if (manual == null) return nearest;
        if (nearest == null) return manual;
        return manual.getLocation().distSqr(pos) < nearest.getLocation().distSqr(pos) ? manual : nearest;
    }

    /// Vanilla structure search does not look at custom placements
    private static @Nullable StructureServerDepositLocation getNearestManual(
            ServerLevel level, HolderSet<Structure> structures, BlockPos pos, boolean allowFound, int searchRadiusChunks
    ) {
        StructureServerDepositLocation nearest = null;
        double distance = Double.MAX_VALUE;
        var origin = new ChunkPos(pos);
        var generatorState = level.getChunkSource().getGeneratorState();
        for (var holder : structures) {
            if (!(holder.value() instanceof DepositStructure deposit)) continue;
            var key = holder.unwrapKey().orElse(null);
            if (key == null) continue;
            // Only consider manual placements enabled for this dimension's biome source.
            if (generatorState.getPlacementsForStructure(holder).stream()
                    .noneMatch(ManualStructurePlacement.class::isInstance)) continue;
            for (var placement : deposit.manualPlacements()) {
                var chunk = placement.chunkPos();
                if (chunk.getChessboardDistance(origin) > searchRadiusChunks) continue;
                var candidate = new StructureServerDepositLocation(level, key, chunk);
                if (!allowFound && candidate.isFound(level)) continue;
                candidate.computePreciseLocation();
                if (!candidate.isValid()) continue;
                double candidateDistance = candidate.getLocation().distSqr(pos);
                if (candidateDistance >= distance) continue;
                nearest = candidate;
                distance = candidateDistance;
            }
        }
        return nearest;
    }

    public static StructureServerDepositLocation of(ServerLevel sl, CompoundTag nbt) {
        var key = ResourceKey.create(Registries.STRUCTURE, ResourceLocation.parse(nbt.getString("id")));
        var origin = new ChunkPos(nbt.getLong("start_chunk"));
        var location = new StructureServerDepositLocation(sl, key, origin);
        if (nbt.contains("center", Tag.TAG_LONG)) location.center = BlockPos.of(nbt.getLong("center"));
        return location;
    }

    private static int getSpacing(ServerLevel sl, ResourceKey<Structure> key) {
        var structure = sl.registryAccess().registryOrThrow(Registries.STRUCTURE).getHolderOrThrow(key);
        return getSpacing(sl, structure);
    }

    private static int getSpacing(ServerLevel sl, TagKey<Structure> tag) {
        var structures = sl.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(tag).orElse(null);
        if (structures == null) {
            CreateRNS.LOGGER.error("Failed to resolve structure tag {}. Using default spacing of {}",
                    tag.location(), RNSPacks.DEFAULT_SPACING);
            return RNSPacks.DEFAULT_SPACING;
        }

        int spacing = Integer.MAX_VALUE;
        for (var structure : structures) {
            spacing = Math.min(spacing, getSpacing(sl, structure));
        }

        return spacing;
    }

    private static int getSpacing(ServerLevel sl, Holder<Structure> structure) {
        var key = structure.unwrapKey().orElse(null);
        int spacing = sl.getChunkSource().getGeneratorState().getPlacementsForStructure(structure).stream()
                .filter(RandomSpreadStructurePlacement.class::isInstance)
                .map(p -> ((RandomSpreadStructurePlacement) p).spacing())
                .min(Integer::compareTo)
                .orElse(-1);
        if (spacing == -1) {
            spacing = RNSPacks.DEFAULT_SPACING;
            // Manual deposit search does not require spacing and manual-only deposits are not expected to have it defined
            if (structure.value() instanceof DepositStructure deposit && !deposit.manualPlacements().isEmpty()) return spacing;
            var id = key == null ? "<unknown>" : key.location();
            CreateRNS.LOGGER.error("Failed to resolve spacing of structure {}. Using default spacing of {}",
                    id, spacing);
        }
        return spacing;
    }

    protected final ServerLevel level;
    protected @Nullable BlockPos center;
    protected @Nullable StructureStart start;

    public StructureServerDepositLocation(ServerLevel sl, ResourceKey<Structure> key, ChunkPos structureStartPos) {
        super(key, structureStartPos);
        level = sl;
    }

    @Override
    public BlockPos getLocation() {
        return (center != null) ? center : origin.getBlockAt(7, 62, 7);
    }

    @Override
    public boolean computePreciseLocation() {
        if (center != null) return true;

        var start = getStartIfLoaded();
        if (start == null || !start.isValid()) return false;

        center = start.getBoundingBox().getCenter();
        return true;
    }

    @Override
    public boolean isValid() {
        var start = getStartIfLoaded();
        if (start != null) return start.isValid();
        return center != null || level.structureManager().shouldGenerateStructures();
    }

    @Override
    public String getTypeStr() {
        return center == null ? "ungenerated" : "generated";
    }

    @Override
    public String getLocationStr() {
        return center == null
                ? origin.getMiddleBlockX() + ",~," + origin.getMiddleBlockZ()
                : center.getX() + "," + center.getY() + "," + center.getZ();
    }

    public CompoundTag serialize() {
        var root = new CompoundTag();
        root.putString("id", key.location().toString());
        root.putLong("start_chunk", origin.toLong());
        if (center != null) root.putLong("center", center.asLong());
        return root;
    }

    private @Nullable StructureStart getStartIfLoaded() {
        if (start != null) return start;
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(key);
        if (structure == null) return start = StructureStart.INVALID_START;

        // Read completed structure starts without scheduling chunk loading or generation.
        var holder = ((ChunkMapAccessor) level.getChunkSource().chunkMap)
                .create_rns$getVisibleChunkIfPresent(origin.toLong());
        if (holder == null) return null;
        var future = holder.getFutureIfPresentUnchecked(ChunkStatus.STRUCTURE_STARTS);
        var result = future.isCompletedExceptionally() ? null : future.getNow(null);
        var chunk = result == null ? null : result.left().orElse(null);
        if (chunk == null) return null;
        start = level.structureManager().getStartForStructure(SectionPos.bottomOf(chunk), structure, chunk);
        // A loaded chunk with no start is known to be invalid; an unavailable chunk stays unresolved.
        if (start == null) start = StructureStart.INVALID_START;
        return start;
    }
}
