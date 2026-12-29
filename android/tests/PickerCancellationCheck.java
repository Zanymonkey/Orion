package org.orion.radar;

public final class PickerCancellationCheck {
    private static int checks;
    private static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("Picker cancellation check " + checks);
    }

    private static final class Scenario {
        int backs, waits, reports;
        boolean picker = true, app;
        int failures;
        boolean backFails;
        String afterTimeout = "picker";
        AssertionError first = new AssertionError("first timeout");
        AssertionError second = new AssertionError("second timeout");

        void run() {
            PickerCancellation.cancel(() -> {
                backs++;
                if (backFails) throw new AssertionError("Back rejected");
                check(picker && !app);
            }, () -> {
                waits++;
                if (waits <= failures) {
                    picker = "picker".equals(afterTimeout);
                    app = "app".equals(afterTimeout);
                    throw waits == 1 ? first : second;
                }
                picker = false;
                app = true;
            }, () -> picker, () -> app, error -> {
                check(error == first);
                reports++;
            });
        }
    }

    private static AssertionError failure(Scenario scenario) {
        try { scenario.run(); }
        catch (AssertionError error) { return error; }
        throw new AssertionError("Expected failure");
    }

    public static void main(String[] args) {
        Scenario normal = new Scenario();
        normal.run();
        check(normal.backs == 1 && normal.waits == 1 && normal.reports == 0 && normal.app);
        Scenario layered = new Scenario(); layered.failures = 1;
        layered.run();
        check(layered.backs == 2 && layered.waits == 2 && layered.reports == 1 && layered.app);
        Scenario late = new Scenario(); late.failures = 1; late.afterTimeout = "app";
        late.run();
        check(late.backs == 1 && late.waits == 1 && late.reports == 0 && late.app);
        Scenario unrelated = new Scenario(); unrelated.failures = 1; unrelated.afterTimeout = "other";
        check(failure(unrelated) == unrelated.first);
        check(unrelated.backs == 1 && unrelated.reports == 0);
        Scenario stuck = new Scenario(); stuck.failures = 2;
        check(failure(stuck) == stuck.second);
        check(stuck.backs == 2 && stuck.waits == 2 && stuck.reports == 1);
        check(stuck.second.getSuppressed().length == 1 && stuck.second.getSuppressed()[0] == stuck.first);
        Scenario rejected = new Scenario(); rejected.backFails = true;
        check(failure(rejected).getMessage().equals("Back rejected"));
        check(rejected.backs == 1 && rejected.waits == 0 && rejected.reports == 0);
        var trace = new PickerCancellation.ForegroundTrace();
        trace.record("");
        trace.record("com.android.documentsui");
        trace.record("com.android.documentsui");
        trace.record("android");
        check(trace.describe().equals("[<none>, com.android.documentsui, android]"));
        trace.record("not a package / private filename");
        check(trace.describe().contains("<invalid>") && !trace.describe().contains("private"));
        check(PickerCancellation.diagnosticIdentifier("android.widget.FrameLayout")
                .equals("android.widget.FrameLayout"));
        check(PickerCancellation.diagnosticIdentifier("x".repeat(161)).equals("<invalid>"));
        for (int i = 0; i < 20; i++) trace.record("test.pkg" + i);
        check(trace.describe().contains("test.pkg3") && !trace.describe().contains("test.pkg4")
                && trace.describe().contains("additional transitions omitted"));
        System.out.println("Picker cancellation: " + checks + " checks passed");
    }
}
