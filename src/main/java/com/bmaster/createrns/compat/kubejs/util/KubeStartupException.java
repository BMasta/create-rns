package com.bmaster.createrns.compat.kubejs.util;

import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Carries script attribution through Rhino's wrapped Java exceptions and deferred startup validation. */
@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public final class KubeStartupException extends RuntimeException {
    private KubeSourceLine source = KubeSourceLine.UNKNOWN;

    public KubeStartupException(String message) {
        super(message);
    }

    public KubeStartupException(@Nullable String message, Throwable cause) {
        super(message == null ? cause.toString() : message, cause);
    }

    public KubeSourceLine source() {
        return source;
    }

    public KubeStartupException source(KubeSourceLine source) {
        if (this.source.isUnknown()) this.source = source;
        return this;
    }
}
