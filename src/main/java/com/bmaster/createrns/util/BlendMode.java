package com.bmaster.createrns.util;

import com.mojang.serialization.Codec;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.util.StringRepresentable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public enum BlendMode implements StringRepresentable {
    NORMAL,
    OVERLAY;

    public static final Codec<BlendMode> CODEC = StringRepresentable.fromValues(BlendMode::values);

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
