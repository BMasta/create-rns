package com.bmaster.createrns.content.deposit.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public record ManualDepositPlacement(int x, int z, Optional<ResourceLocation> template) {
    public static final int MAX_COORDINATE = 29_999_984;

    public static final Codec<ManualDepositPlacement> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(-MAX_COORDINATE, MAX_COORDINATE).fieldOf("x").forGetter(ManualDepositPlacement::x),
            Codec.intRange(-MAX_COORDINATE, MAX_COORDINATE).fieldOf("z").forGetter(ManualDepositPlacement::z),
            ResourceLocation.CODEC.optionalFieldOf("template").forGetter(ManualDepositPlacement::template)
    ).apply(i, ManualDepositPlacement::new));

    public static final Codec<List<ManualDepositPlacement>> LIST_CODEC = CODEC.listOf().validate(placements -> {
        var chunks = new HashSet<ChunkPos>();
        for (var placement : placements) {
            if (!chunks.add(placement.chunkPos())) {
                return DataResult.error(() -> "Duplicate manual deposit chunk: " + placement.chunkPos());
            }
        }
        return DataResult.success(placements);
    });

    public ChunkPos chunkPos() {
        return new ChunkPos(x >> 4, z >> 4);
    }
}
