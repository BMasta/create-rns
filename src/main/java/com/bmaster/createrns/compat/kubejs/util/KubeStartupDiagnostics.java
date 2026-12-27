package com.bmaster.createrns.compat.kubejs.util;

import dev.latvian.mods.kubejs.event.EventExceptionHandler;
import dev.latvian.mods.kubejs.script.SourceLine;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

public final class KubeStartupDiagnostics {
    public enum Severity { ERROR, WARNING }

    // The thread processing the events collects diagnostics here. The completed snapshot retains
    // them for reporting during server data generation, even if a client initialized it first.
    private static final ThreadLocal<List<Diagnostic>> PENDING_DIAGNOSTICS = new ThreadLocal<>();

    public static EventExceptionHandler eventHandler(String eventName) {
        return (event, listener, error) -> {
            add(new Diagnostic(Severity.ERROR, "Error in '" + eventName + "'", SourceLine.UNKNOWN, error));
            return null;
        };
    }

    public static void error(String message, SourceLine sourceLine) {
        add(new Diagnostic(Severity.ERROR, message, sourceLine, null));
    }

    public static void warn(String message, SourceLine sourceLine) {
        add(new Diagnostic(Severity.WARNING, message, sourceLine, null));
    }

    public static void add(Diagnostic diagnostic) {
        var capture = PENDING_DIAGNOSTICS.get();
        if (capture == null) {
            throw new IllegalStateException("Startup diagnostic outside event processing: " + diagnostic.message(),
                    diagnostic.error());
        }
        capture.add(diagnostic);
    }

    public static <T> T capture(List<Diagnostic> diagnostics, Supplier<T> action) {
        var previous = PENDING_DIAGNOSTICS.get();
        PENDING_DIAGNOSTICS.set(diagnostics);
        try {
            return action.get();
        } finally {
            if (previous == null) PENDING_DIAGNOSTICS.remove();
            else PENDING_DIAGNOSTICS.set(previous);
        }
    }

    private KubeStartupDiagnostics() {
    }

    public record Diagnostic(Severity severity, String message, SourceLine source, @Nullable Throwable error) {}
}
