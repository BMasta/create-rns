package com.bmaster.createrns.util;

import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.UnknownNullability;

public interface ISidedNBTSerializable<T extends Tag> {
    @UnknownNullability T serializeNBT(boolean clientPacket);

    void deserializeNBT(T tag, boolean clientPacket);
}
