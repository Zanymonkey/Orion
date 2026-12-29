package org.orion.radar;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Test-only, bounded cancellation of a real DocumentsUI session. */
final class PickerCancellation {
    private PickerCancellation() {}

    /** Bounded test diagnostics; retain package/class identifiers only, never document labels. */
    static String diagnosticIdentifier(String value) {
        if (value == null || value.isEmpty()) return "<none>";
        return value.length() <= 160 && value.matches("[A-Za-z0-9_.$]+") ? value : "<invalid>";
    }

    static final class ForegroundTrace {
        private final java.util.List<String> transitions = new java.util.ArrayList<>();
        private String previous;
        private boolean truncated;

        void record(String value) {
            String safe = diagnosticIdentifier(value);
            if (safe.equals(previous)) return;
            previous = safe;
            if (transitions.size() < 8) transitions.add(safe);
            else truncated = true;
        }

        String describe() {
            return transitions.toString() + (truncated ? " (additional transitions omitted)" : "");
        }
    }

    static void cancel(Runnable back, Runnable awaitReturn, BooleanSupplier pickerVisible,
            BooleanSupplier appVisible, Consumer<AssertionError> reportRecovery) {
        back.run();
        try {
            awaitReturn.run();
        } catch (AssertionError first) {
            // A Back can close an internal picker layer without leaving DocumentsUI.
            // Never send another Back to ORION or to an unrelated foreground app.
            if (appVisible.getAsBoolean()) return;
            if (!pickerVisible.getAsBoolean()) throw first;
            reportRecovery.accept(first);
            try {
                back.run();
                awaitReturn.run();
            } catch (AssertionError second) {
                if (second != first) second.addSuppressed(first);
                throw second;
            }
        }
    }
}
