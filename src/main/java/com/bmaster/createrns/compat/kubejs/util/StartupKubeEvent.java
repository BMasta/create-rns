package com.bmaster.createrns.compat.kubejs.util;

import dev.latvian.mods.kubejs.event.EventJS;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public abstract class StartupKubeEvent extends EventJS implements StartupJSObject.Owner {
    private final StartupJSObject jsObject;

    protected StartupKubeEvent(String eventName, String creationMethods) {
        jsObject = new StartupJSObject(this, eventName, creationMethods);
    }

    @Override
    public final StartupJSObject jsObject() {
        return jsObject;
    }
}
