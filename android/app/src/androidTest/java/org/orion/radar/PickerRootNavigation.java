package org.orion.radar;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Test-only navigation: recover once before selecting a document, never after. */
final class PickerRootNavigation {
    private PickerRootNavigation() {}

    static void select(Runnable openRoots, Runnable selectRoot, Runnable tapRoot,
            Runnable awaitFile, BooleanSupplier stillPicker, Consumer<AssertionError> diagnostic,
            Runnable selectFile) {
        openRoots.run();
        selectRoot.run();
        try {
            awaitFile.run();
        } catch (AssertionError first) {
            if (!stillPicker.getAsBoolean()) throw first;
            diagnostic.accept(first);
            try {
                openRoots.run();
                tapRoot.run();
                awaitFile.run();
            } catch (AssertionError second) {
                if (second != first) second.addSuppressed(first);
                throw second;
            }
        }
        selectFile.run();
    }
}
