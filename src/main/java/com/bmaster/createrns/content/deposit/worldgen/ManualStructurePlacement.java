package com.bmaster.createrns.content.deposit.worldgen;

import com.bmaster.createrns.RNSStructures;
import com.mojang.serialization.MapCodec;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Optional;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class ManualStructurePlacement extends StructurePlacement {
    public static final MapCodec<ManualStructurePlacement> CODEC = Structure.CODEC.fieldOf("structure")
            .xmap(ManualStructurePlacement::new, placement -> placement.structure);

    private final Holder<Structure> structure;

    public ManualStructurePlacement(Holder<Structure> structure) {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1, 0, Optional.empty());
        this.structure = structure;
    }

    @Override
    public StructurePlacementType<?> type() {
        return RNSStructures.MANUAL_DEPOSIT_PLACEMENT.get();
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        return structure.value() instanceof DepositStructure deposit
                && deposit.manualPlacement(new ChunkPos(x, z)) != null;
    }
}
