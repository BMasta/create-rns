package com.bmaster.createrns.util;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.UnknownNullability;

public interface ISidedNBTSerializable<T extends Tag> {
    @UnknownNullability T serializeNBT(HolderLookup.Provider provider, boolean clientPacket);

    void deserializeNBT(HolderLookup.Provider provider, T tag, boolean clientPacket);
}
