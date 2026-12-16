package com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead;

import com.bmaster.createrns.RNSBlocks;
import com.bmaster.createrns.RNSTags.RNSBlockTags;
import com.bmaster.createrns.content.deposit.mining.contraption.attachment.FaceAttachedMinerComponentBlock;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementSet;
import com.bmaster.createrns.util.TextureLayer;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// Acts as a multiblock controller for mine head sizes above SMALL
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MineHeadBlockEntity extends SmartBlockEntity {
    public static Map<Block, Integer> materialsFromNBT(RegistryAccess access, CompoundTag tag, MineHeadSize size) {
        if (size == MineHeadSize.SMALL) return Map.of();
        // Backwards compatibility
        if (!(tag.get("materials") instanceof ListTag matsTag) ||
                !(tag.get("replaced_material") instanceof CompoundTag replMatTag)) {
            return Map.ofEntries(Map.entry(Blocks.IRON_BLOCK, size.materialCount));
        }

        var blockReg = access.lookupOrThrow(Registries.BLOCK);
        assert matsTag.size() + 1 == size.materialCount;
        var mats = new Object2IntOpenHashMap<Block>(size.materialCount);
        for (var matTag : matsTag) {
            mats.addTo(NbtUtils.readBlockState(blockReg, (CompoundTag) matTag).getBlock(), 1);
        }
        mats.addTo(NbtUtils.readBlockState(blockReg, replMatTag).getBlock(), 1);

        return Map.copyOf(mats);
    }

    public static @Nullable BlockPos findOwnerController(LevelReader level, BlockPos occupiedPos) {
        BlockPos foundPos = null;
        int bestDist = Integer.MAX_VALUE;
        int r = MineHeadSize.values()[MineHeadSize.values().length - 1].tipOffset;

        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    var candidatePos = occupiedPos.offset(x, y, z);
                    var candidateState = level.getBlockState(candidatePos);
                    if (!candidateState.is(RNSBlocks.MINE_HEAD.get())) continue;

                    var occupiedByCandidate = getOccupiedPositions(candidatePos, candidateState);
                    if (!occupiedByCandidate.contains(occupiedPos)) continue;

                    int dist = Math.abs(x) + Math.abs(y) + Math.abs(z);
                    if (dist < bestDist) {
                        foundPos = candidatePos;
                        bestDist = dist;
                    } else if (dist == bestDist && !candidatePos.equals(foundPos)) {
                        return null;
                    }
                }
            }
        }

        return foundPos;
    }

    public static List<BlockPos> getOccupiedPositions(BlockPos controllerPos, BlockState controllerState) {
        var direction = MineHeadBlock.getConnectedDirection(controllerState);
        var size = controllerState.getValue(MineHeadBlock.SIZE);
        return size.getOccupiedPositions(controllerPos, direction);
    }

    public static void formMultiblock(Level level, BlockPos tipPos) {
        var tipState = level.getBlockState(tipPos);
        var direction = MineHeadBlock.getConnectedDirection(tipState);
        var size = MineHeadSize.SMALL;

        // Find the largest available size and direction required for that size.
        // If bigger sizes aren't available, preserve the direction of the placed tip.
        for (var dir : Direction.values()) {
            var candidateSize = maxSizeForDirection(level, dir, tipPos);
            if (candidateSize.ordinal() > size.ordinal()) {
                direction = dir;
                size = candidateSize;
            }
            if (size.ordinal() >= MineHeadSize.values().length - 1) break;
        }

        // Delegate multiblock creation to the controller BE
        if (size != MineHeadSize.SMALL) {
            var controllerPos = size.getControllerPos(tipPos, direction);
            var controllerState = FaceAttachedMinerComponentBlock.withConnectedDirection(tipState, direction)
                    .setValue(MineHeadBlock.SIZE, size);
            var replacedBlock = level.getBlockState(controllerPos);
            level.setBlock(controllerPos, controllerState, Block.UPDATE_ALL);
            var controllerBE = Objects.requireNonNull((MineHeadBlockEntity) level.getBlockEntity(controllerPos));
            controllerBE.formMultiblock(replacedBlock);
        }

    }

    public static void breakMultiblock(Level level, BlockPos controllerPos, BlockState controllerState) {
        if (!controllerState.is(RNSBlocks.MINE_HEAD.get())) return;
        var size = controllerState.getValue(MineHeadBlock.SIZE);
        if (size == MineHeadSize.SMALL) return;
        if (!(level.getBlockEntity(controllerPos) instanceof MineHeadBlockEntity controllerBE)) return;
        if (controllerBE.dismantling) return;
        controllerBE.dismantling = true;
        try {
            level.setBlock(controllerPos, controllerBE.breakMultiblock(controllerState), Block.UPDATE_ALL);
        } finally {
            controllerBE.dismantling = false;
        }
    }

    private static MineHeadSize maxSizeForDirection(Level level, Direction direction, BlockPos tipPos) {
        MineHeadSize computedSize = MineHeadSize.SMALL;
        var sizes = MineHeadSize.values();
        // Try from largest to smallest
        for (int i = sizes.length - 1; i >= 0; i--) {
            var controllerPos = sizes[i].getControllerPos(tipPos, direction);
            boolean accepted = true;
            for (var pos : sizes[i].getOccupiedPositions(controllerPos, direction)) {
                if (pos.equals(tipPos)) continue;
                // Reject materials that have block entities
                if (level.getBlockState(pos).is(RNSBlockTags.MINE_HEAD_MATERIALS) && level.getBlockEntity(pos) == null) continue;
                accepted = false;
                break;
            }
            if (!accepted) continue;
            computedSize = sizes[i];
            break;
        }
        return computedSize;
    }

    public volatile List<TextureLayer> activeTextures = List.of();

    protected @Nullable List<BlockState> materials = null;
    protected @Nullable BlockState replacedMaterial = null;
    protected boolean dismantling = false;

    public MineHeadBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /// Overlay order, from the base outwards: the highest-priority catalyst is applied last.
    public void updateActiveTextures(Collection<Holder<CatalystRequirementSet>> activeCRSes) {
        var size = getBlockState().getValue(MineHeadBlock.SIZE);
        activeTextures = activeCRSes.stream()
                .distinct()
                .filter(holder -> holder.value().mineHeadTexture.isPresent())
                .sorted(Comparator.comparingInt((Holder<CatalystRequirementSet> holder) -> holder.value().displayPriority)
                        .thenComparing(holder -> CatalystRequirementSet.id(holder).toString()).reversed())
                .map(holder -> holder.value().mineHeadTexture.orElseThrow().forSize(size))
                .toList();
    }

    protected void formMultiblock(BlockState replacedBlock) {
        var level = Objects.requireNonNull(getLevel());
        var pos = getBlockPos();
        var controllerState = level.getBlockState(pos);
        var facing = MineHeadBlock.getConnectedDirection(controllerState);
        var size = controllerState.getValue(MineHeadBlock.SIZE);
        assert size != MineHeadSize.SMALL;

        // Save materials (their order and positions are deterministic)
        var positions = getOccupiedPositions(pos, controllerState);
        var materials = new ArrayList<BlockState>(positions.size());
        for (var bp : positions) {
            if (bp.equals(size.getTipPos(pos, facing)) || bp.equals(pos)) continue;
            materials.add(level.getBlockState(bp));
        }
        assert materials.size() + 1 == size.materialCount;
        this.materials = materials;
        this.replacedMaterial = replacedBlock;

        // Place part blocks
        var part = RNSBlocks.MINE_HEAD_PART.getDefaultState();
        for (var p : positions) {
            if (p.equals(pos)) continue;
            if (level.getBlockState(p).equals(part)) continue;
            level.setBlock(p, part, Block.UPDATE_ALL);
        }
    }

    protected BlockState breakMultiblock(BlockState controllerState) {
        var size = controllerState.getValue(MineHeadBlock.SIZE);
        assert size != MineHeadSize.SMALL;

        var level = Objects.requireNonNull(getLevel());
        var pos = getBlockPos();
        var facing = MineHeadBlock.getConnectedDirection(controllerState);
        var tipPos = size.getTipPos(pos, facing);
        var positions = getOccupiedPositions(pos, controllerState);

        // Backwards compatibility
        if (materials == null || replacedMaterial == null) {
            materials = new ArrayList<>();
            for (var bp : positions) {
                if (bp.equals(tipPos) || bp.equals(pos)) continue;
                materials.add(Blocks.IRON_BLOCK.defaultBlockState());
            }
            replacedMaterial = Blocks.IRON_BLOCK.defaultBlockState();
        }
        assert materials.size() + 1 == size.materialCount && positions.size() - 1 == size.materialCount;

        // Restore the tip
        var smallMineHead = FaceAttachedMinerComponentBlock.withConnectedDirection(
                RNSBlocks.MINE_HEAD.getDefaultState(), facing);
        level.setBlock(tipPos, smallMineHead, Block.UPDATE_ALL);

        // Restore the materials
        var matIter = materials.iterator();
        for (var bp : positions) {
            if (bp.equals(tipPos) || bp.equals(pos)) continue;
            level.setBlock(bp, matIter.next(), Block.UPDATE_ALL);
        }

        return replacedMaterial;
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    @Override
    public AABB getRenderBoundingBox() {
        var occupied = getOccupiedPositions(worldPosition, getBlockState());
        if (occupied.isEmpty()) return super.getRenderBoundingBox();

        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (var pos : occupied) {
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }

        // Include scaled model overhang near tip/base so frustum culling does not drop visible geometry.
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1).inflate(1.0);
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        var matsTag = new ListTag();
        if (materials != null) {
            for (var bs : materials) {
                matsTag.add(NbtUtils.writeBlockState(bs));
            }
            tag.put("materials", matsTag);
        }
        if (replacedMaterial != null) {
            tag.put("replaced_material", NbtUtils.writeBlockState(replacedMaterial));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        var blockReg = registries.lookupOrThrow(Registries.BLOCK);

        if (tag.getList("materials", ListTag.TAG_COMPOUND) instanceof ListTag matsTag) {
            materials = new ArrayList<>(matsTag.size());
            for (var matTag : matsTag) {
                materials.add(NbtUtils.readBlockState(blockReg, (CompoundTag) matTag));
            }
        }
        if (tag.get("replaced_material") instanceof CompoundTag replacedMatTag) {
            replacedMaterial = NbtUtils.readBlockState(blockReg, replacedMatTag);
        }
    }
}
