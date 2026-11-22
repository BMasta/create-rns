package com.bmaster.createrns.compat;

import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.LoadingModList;

@SuppressWarnings("SpellCheckingInspection")
public enum Mods {
    KUBEJS("kubejs"),
    EMI("emi"),
    NEW_AGE("create_new_age"),
    NUCLEAR("createnuclear"),
    AE2("ae2"),
    METALLURGY("createmetallurgy"),
    XAERO("xaeroworldmap"),
    JOURNEY("journeymap");

    public final String ID;

    Mods(String id) {
        this.ID = id;
    }

    public boolean isLoaded() {
        var modList = ModList.get();
        if (modList != null) return modList.isLoaded(ID);
        else return LoadingModList.get().getModFileById(ID) != null;
    }
}
