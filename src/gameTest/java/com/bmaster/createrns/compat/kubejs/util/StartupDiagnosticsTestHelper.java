package com.bmaster.createrns.compat.kubejs.util;

import java.util.ArrayList;
import java.util.List;

/** Captures diagnostics from standalone builder calls outside a processor. */
public final class StartupDiagnosticsTestHelper {
    public static List<KubeStartupDiagnostics.Diagnostic> capture(Runnable action) {
        var diagnostics = new ArrayList<KubeStartupDiagnostics.Diagnostic>();
        return KubeStartupDiagnostics.capture(diagnostics, () -> {
            action.run();
            return List.copyOf(diagnostics);
        });
    }

    public static List<KubeStartupDiagnostics.Diagnostic> captureErrors(Runnable action) {
        return capture(action).stream()
                .filter(diagnostic -> diagnostic.severity() == KubeStartupDiagnostics.Severity.ERROR).toList();
    }

    private StartupDiagnosticsTestHelper() {
    }
}
