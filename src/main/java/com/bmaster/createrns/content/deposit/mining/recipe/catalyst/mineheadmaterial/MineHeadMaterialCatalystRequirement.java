package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.*;
import com.bmaster.createrns.util.ExtendedHomogenousList;
import com.bmaster.createrns.util.StrictOptionalField;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;
import java.util.Set;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class MineHeadMaterialCatalystRequirement extends CatalystRequirement {
    public static final Codec<MineHeadMaterialCatalystRequirement> CODEC = RecordCodecBuilder.create(i -> i.group(
                    ExtendedHomogenousList.of(Registries.BLOCK).fieldOf("material")
                            .forGetter(c -> c.material),
                    StrictOptionalField.of("count", Codec.intRange(1, Integer.MAX_VALUE), 1)
                            .forGetter(c -> c.count))
            .apply(i, MineHeadMaterialCatalystRequirement::new));
    public static final Codec<MineHeadMaterialCatalystRequirement> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
                    ExtendedHomogenousList.networkOf(Registries.BLOCK).fieldOf("material")
                            .forGetter(c -> c.material),
                    StrictOptionalField.of("count", Codec.INT, 1)
                            .forGetter(c -> c.count))
            .apply(i, MineHeadMaterialCatalystRequirement::new));

    protected static final Set<Class<? extends Catalyst>> RELEVANT_CATALYST_TYPES = Set.of(MineHeadMaterialsCatalyst.class);

    protected final HolderSet<Block> material;
    protected final int count;

    public MineHeadMaterialCatalystRequirement(HolderSet<Block> material, int count) {
        this.material = material;
        this.count = count;
    }

    @Override
    public CatalystRequirementType<? extends CatalystRequirement, ? extends CatalystReservation> type() {
        return CatalystRequirementType.MINE_HEAD_MATERIAL;
    }

    @Override
    public Set<Class<? extends Catalyst>> relevantCatalystTypes() {
        return RELEVANT_CATALYST_TYPES;
    }

    /// For performance reasons, assumes there can only be one mine head materials catalyst per miner
    @Override
    public boolean isSatisfiedBy(Collection<Catalyst> catalysts) {
        for (var c : catalysts) {
            if (!(c instanceof MineHeadMaterialsCatalyst matsCatalyst)) continue;
            int actualCount = 0;
            for (var e : matsCatalyst.materials.entrySet()) {
                if (!e.getKey().defaultBlockState().is(material)) continue;
                actualCount += e.getValue();
            }
            return actualCount >= count;
        }
        return false;
    }

    @Override
    public boolean reserve(Collection<Catalyst> catalysts, CatalystReservations reservations) {
        return isSatisfiedBy(catalysts);
    }
}
