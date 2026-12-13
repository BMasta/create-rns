package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize;

import com.bmaster.createrns.content.deposit.mining.contraption.attachment.minehead.MineHeadSize;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.*;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.util.StringRepresentable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;
import java.util.Set;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class MineHeadSizeCatalystRequirement extends CatalystRequirement {
    public static final MapCodec<MineHeadSizeCatalystRequirement> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            StringRepresentable.fromEnum(MineHeadSize::values).fieldOf("size")
                    .forGetter(c -> c.size))
            .apply(i, MineHeadSizeCatalystRequirement::new));

    protected static final Set<Class<? extends Catalyst>> RELEVANT_CATALYST_TYPES = Set.of(MineHeadSizeCatalyst.class);

    protected MineHeadSize size;

    public MineHeadSizeCatalystRequirement(MineHeadSize size) {
        this.size = size;
    }

    @Override
    public CatalystRequirementType<? extends CatalystRequirement, ? extends CatalystReservation> type() {
        return CatalystRequirementType.MINE_HEAD_SIZE;
    }

    @Override
    public Set<Class<? extends Catalyst>> relevantCatalystTypes() {
        return RELEVANT_CATALYST_TYPES;
    }

    @Override
    public boolean isSatisfiedBy(Collection<Catalyst> catalysts) {
        for (var c : catalysts) {
            if (!(c instanceof MineHeadSizeCatalyst sizeCatalyst)) continue;
            return sizeCatalyst.size.ordinal() >= size.ordinal();
        }
        return false;
    }

    @Override
    public boolean reserve(Collection<Catalyst> catalysts, CatalystReservations reservations) {
        return isSatisfiedBy(catalysts);
    }
}
