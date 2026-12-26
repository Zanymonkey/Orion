package org.orion.radar;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Keep public refresh stages independent, even when reporting a failure throws. */
final class PublicFeedCycle {
    private PublicFeedCycle() {}

    static void run(BooleanSupplier active, IntConsumer failed, Runnable... stages) {
        for (int i = 0; i < stages.length; i++) {
            if (!active.getAsBoolean()) return;
            try {
                stages[i].run();
            } catch (RuntimeException unavailable) {
                // No exception text or source data is passed to the diagnostic.
                if (active.getAsBoolean()) {
                    try {
                        failed.accept(i);
                    } catch (RuntimeException diagnosticUnavailable) {
                        // Diagnostics are best effort; never abort the remaining stages.
                    }
                }
            }
        }
    }

    // A widget lifecycle callback has three independent best-effort stages.
    // In particular, notification service failure must not block cached rendering or refresh.
    static void widgetUpdate(Runnable restore, Runnable render, Runnable refresh, IntConsumer failed) {
        run(() -> true, failed, restore, render, refresh);
    }

    static void finish(BooleanSupplier active, Runnable render, Runnable complete) {
        if (!active.getAsBoolean()) return;
        try {
            render.run();
        } finally {
            if (active.getAsBoolean()) complete.run();
        }
    }
}
