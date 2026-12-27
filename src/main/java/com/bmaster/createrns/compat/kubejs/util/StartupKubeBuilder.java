package com.bmaster.createrns.compat.kubejs.util;

import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public abstract class StartupKubeBuilder implements StartupJSObject.Owner {
    private final StartupJSObject jsObject;

    private @Nullable Boolean valid = null;

    protected StartupKubeBuilder(String eventName, String creationMethods) {
        jsObject = new StartupJSObject(this, eventName, creationMethods);
    }

    @Override
    public final StartupJSObject jsObject() {
        return jsObject;
    }

    /// Call only after configuration finishes. Validation runs at most once.
    public final boolean isValid() {
        if (valid == null) {
            try {
                valid = true;
                assertValid();
            } catch (RuntimeException | Error exception) {
                valid = false;
                throw exception;
            }
        }
        return valid;
    }

    public final void invalidate() {
        valid = false;
    }

    public final void error(String message, boolean fatal) {
        if (fatal) invalidate();
        KubeStartupDiagnostics.error(message, jsObject.errorSource());
    }

    public final void warn(String message) {
        KubeStartupDiagnostics.warn(message, jsObject.errorSource());
    }

    protected abstract void assertValid();
}
