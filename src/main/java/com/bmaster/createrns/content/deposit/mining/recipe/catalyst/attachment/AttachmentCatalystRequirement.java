package com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.Catalyst;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystRequirementType;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.CatalystReservations;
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
public class AttachmentCatalystRequirement extends CatalystRequirement {
    public static final Codec<AttachmentCatalystRequirement> CODEC = RecordCodecBuilder.create(i -> i.group(
                    ExtendedHomogenousList.of(Registries.BLOCK).fieldOf("attachment")
                            .forGetter(c -> c.attachment),
                    StrictOptionalField.of("count", Codec.intRange(1, Integer.MAX_VALUE), 1)
                            .forGetter(c -> c.count))
            .apply(i, AttachmentCatalystRequirement::new));
    public static final Codec<AttachmentCatalystRequirement> STREAM_CODEC = RecordCodecBuilder.create(i -> i.group(
                    ExtendedHomogenousList.networkOf(Registries.BLOCK).fieldOf("attachment")
                            .forGetter(c -> c.attachment),
                    StrictOptionalField.of("count", Codec.INT, 1)
                            .forGetter(c -> c.count))
            .apply(i, AttachmentCatalystRequirement::new));

    protected static final Set<Class<? extends Catalyst>> RELEVANT_CATALYST_TYPES = Set.of(AttachmentCatalyst.class);

    public final HolderSet<Block> attachment;
    public final int count;

    public AttachmentCatalystRequirement(HolderSet<Block> attachment, int count) {
        this.attachment = attachment;
        this.count = count;
    }

    @Override
    public CatalystRequirementType<AttachmentCatalystRequirement, AttachmentCatalystReservation> type() {
        return CatalystRequirementType.ATTACHMENT;
    }

    @Override
    public Set<Class<? extends Catalyst>> relevantCatalystTypes() {
        return RELEVANT_CATALYST_TYPES;
    }

    @Override
    public boolean isSatisfiedBy(Collection<Catalyst> catalysts) {
        int actualCount = 0;
        for (var c : catalysts) {
            if (!(c instanceof AttachmentCatalyst attachmentCatalyst)) continue;
            if (!attachmentCatalyst.attachmentBlock.defaultBlockState().is(this.attachment)) continue;
            actualCount += attachmentCatalyst.count;
            if (actualCount >= this.count) return true;
        }
        return false;
    }

    @Override
    public boolean reserve(Collection<Catalyst> catalysts, CatalystReservations reservations) {
        return isSatisfiedBy(catalysts);
    }
}
