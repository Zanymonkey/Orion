package org.orion.radar;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Test-only, bounded cancellation of a real DocumentsUI session. */
final class PickerCancellation {
    private PickerCancellation() {}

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
