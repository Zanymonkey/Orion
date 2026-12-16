package org.orion.radar;

import java.util.ArrayList;
import java.util.List;

final class PickerRootNavigationCheck {
    private static void check(boolean value) {
        if (!value) throw new AssertionError("Unexpected picker recovery behavior");
    }

    private static void scenario(int misses, boolean stillPicker, String failAt, List<String> expected,
            boolean shouldFail, int suppressed) {
        var calls = new ArrayList<String>();
        int[] remaining = {misses};
        java.util.function.Consumer<String> action = name -> {
            calls.add(name);
            if (name.equals(failAt)) throw new AssertionError(name);
        };
        AssertionError failure = null;
        try {
            PickerRootNavigation.select(() -> action.accept("open"), () -> action.accept("root"),
                    () -> action.accept("tap"), () -> {
                        action.accept("await");
                        if (remaining[0]-- > 0) throw new AssertionError("missing file");
                    }, () -> { calls.add("foreground"); return stillPicker; },
                    e -> action.accept("diagnostic"), () -> action.accept("file"));
        } catch (AssertionError e) { failure = e; }
        check(calls.equals(expected));
        check((failure != null) == shouldFail);
        if (failure != null) check(failure.getSuppressed().length == suppressed);
    }

    public static void main(String[] args) {
        scenario(0, true, "", List.of("open", "root", "await", "file"), false, 0);
        scenario(1, true, "", List.of("open", "root", "await", "foreground", "diagnostic", "open", "tap", "await", "file"), false, 0);
        scenario(2, true, "", List.of("open", "root", "await", "foreground", "diagnostic", "open", "tap", "await"), true, 1);
        scenario(1, false, "", List.of("open", "root", "await", "foreground"), true, 0);
        scenario(0, true, "root", List.of("open", "root"), true, 0);
        scenario(0, true, "file", List.of("open", "root", "await", "file"), true, 0);
        scenario(1, true, "tap", List.of("open", "root", "await", "foreground", "diagnostic", "open", "tap"), true, 1);
        System.out.println("Picker root navigation: 7 scenarios passed");
    }
}
