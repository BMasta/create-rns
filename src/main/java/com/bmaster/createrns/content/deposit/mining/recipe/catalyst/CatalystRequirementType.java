package com.bmaster.createrns.content.deposit.mining.recipe.catalyst;

import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.attachment.AttachmentCatalystReservation;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.fluid.FluidCatalystReservation;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial.MineHeadMaterialCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadmaterial.MineHeadMaterialsCatalystReservation;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalystRequirement;
import com.bmaster.createrns.content.deposit.mining.recipe.catalyst.mineheadsize.MineHeadSizeCatalystReservation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CatalystRequirementType<T extends CatalystRequirement, R extends CatalystReservation> {
    static final Map<String, CatalystRequirementType<? extends CatalystRequirement, ? extends CatalystReservation>> BY_NAME = new LinkedHashMap<>();

    public static final CatalystRequirementType<FluidCatalystRequirement, FluidCatalystReservation> FLUID =
            register("fluid", FluidCatalystRequirement.CODEC, FluidCatalystRequirement.STREAM_CODEC,
                    FluidCatalystReservation::new);
    public static final CatalystRequirementType<AttachmentCatalystRequirement, AttachmentCatalystReservation> ATTACHMENT =
            register("attachment", AttachmentCatalystRequirement.CODEC, AttachmentCatalystRequirement.STREAM_CODEC,
                    () -> AttachmentCatalystReservation.INSTANCE);
    public static final CatalystRequirementType<MineHeadMaterialCatalystRequirement, MineHeadMaterialsCatalystReservation> MINE_HEAD_MATERIAL =
            register("mine_head_material", MineHeadMaterialCatalystRequirement.CODEC, MineHeadMaterialCatalystRequirement.STREAM_CODEC,
                    () -> MineHeadMaterialsCatalystReservation.INSTANCE);
    public static final CatalystRequirementType<MineHeadSizeCatalystRequirement, MineHeadSizeCatalystReservation> MINE_HEAD_SIZE =
            register("mine_head_size", MineHeadSizeCatalystRequirement.CODEC, MineHeadSizeCatalystRequirement.CODEC,
                    () -> MineHeadSizeCatalystReservation.INSTANCE);

    public static final Codec<CatalystRequirementType<?, ?>> CODEC = Codec.STRING.comapFlatMap(
            CatalystRequirementType::getByName,
            CatalystRequirementType::name
    );
    public static final Codec<CatalystRequirementType<?, ?>> STREAM_CODEC = Codec.STRING.comapFlatMap(
            CatalystRequirementType::getByName,
            CatalystRequirementType::name
    );

    private final String name;
    private final Codec<T> codec;
    private final Codec<T> streamCodec;
    private final Supplier<R> reservationFactory;

    private CatalystRequirementType(String name, Codec<T> codec, Codec<T> streamCodec, Supplier<R> reservationFactory) {
        this.name = name;
        this.codec = codec;
        this.streamCodec = streamCodec;
        this.reservationFactory = reservationFactory;
    }

    public String name() {
        return name;
    }

    public Codec<T> codec() {
        return codec;
    }

    public Codec<T> streamCodec() {
        return streamCodec;
    }

    public R createReservation() {
        return reservationFactory.get();
    }

    private static DataResult<CatalystRequirementType<?, ?>> getByName(String name) {
        var type = BY_NAME.get(name);
        if (type != null) return DataResult.success(type);
        return DataResult.error(() -> "Unknown catalyst requirement type: " + name);
    }

    private static <T extends CatalystRequirement, R extends CatalystReservation> CatalystRequirementType<T, R> register(
            String name, Codec<T> codec, Codec<T> streamCodec, Supplier<R> reservationFactory
    ) {
        var type = new CatalystRequirementType<>(name, codec, streamCodec, reservationFactory);
        var previous = BY_NAME.putIfAbsent(name, type);
        if (previous != null) throw new IllegalStateException("Duplicate catalyst requirement type: " + name);
        return type;
    }
}
