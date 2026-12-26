package org.orion.radar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PublicFeedCycleCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }

    public static void main(String[] args) {
        AtomicBoolean active = new AtomicBoolean(true);
        List<Integer> events = new ArrayList<>();
        PublicFeedCycle.run(active::get, i -> events.add(-i - 1),
                () -> { throw new IllegalStateException("storage unavailable"); },
                () -> events.add(2),
                () -> { throw new IllegalArgumentException("invalid cache"); },
                () -> events.add(4));
        check(events.equals(List.of(-1, 2, -3, 4)));
        events.clear();
        PublicFeedCycle.run(active::get, i -> events.add(-i - 1),
                () -> { events.add(1); active.set(false); }, () -> events.add(2));
        check(events.equals(List.of(1)));
        events.clear();
        PublicFeedCycle.run(active::get, i -> events.add(-i - 1), () -> events.add(1));
        check(events.isEmpty());
        PublicFeedCycle.finish(active::get, () -> events.add(1), () -> events.add(2));
        check(events.isEmpty());
        active.set(true);
        PublicFeedCycle.finish(active::get, () -> events.add(1), () -> events.add(2));
        check(events.equals(List.of(1, 2)));
        events.clear();
        try {
            PublicFeedCycle.finish(active::get, () -> { throw new IllegalStateException(); }, () -> events.add(2));
            throw new AssertionError("render exception swallowed");
        } catch (IllegalStateException expected) { check(events.equals(List.of(2))); }
        events.clear();
        PublicFeedCycle.finish(active::get, () -> active.set(false), () -> events.add(2));
        check(events.isEmpty());
        active.set(true);
        PublicFeedCycle.run(active::get, i -> events.add(-i - 1),
                () -> { active.set(false); throw new IllegalStateException(); }, () -> events.add(2));
        check(events.isEmpty());
        active.set(true);
        PublicFeedCycle.run(active::get, i -> { events.add(-i - 1); throw new IllegalStateException("diagnostic unavailable"); },
                () -> { throw new IllegalStateException(); }, () -> events.add(2));
        check(events.equals(List.of(-1, 2)));
        events.clear();
        PublicFeedCycle.run(active::get, i -> { active.set(false); throw new IllegalStateException(); },
                () -> { throw new IllegalStateException(); }, () -> events.add(2));
        check(events.isEmpty());
        // All combinations of service, launcher and scheduling failures still attempt every stage.
        for (int mask = 0; mask < 8; mask++) {
            final int failures = mask;
            events.clear();
            List<Integer> expected = new ArrayList<>();
            Runnable[] stages = new Runnable[3];
            for (int i = 0; i < stages.length; i++) {
                final int stage = i;
                expected.add(i + 1);
                if ((mask & (1 << i)) != 0) expected.add(-i - 1);
                stages[i] = () -> {
                    events.add(stage + 1);
                    if ((failures & (1 << stage)) != 0) throw new IllegalStateException("synthetic");
                };
            }
            PublicFeedCycle.widgetUpdate(stages[0], stages[1], stages[2], i -> {
                events.add(-i - 1);
                throw new IllegalStateException("synthetic diagnostic failure");
            });
            check(events.equals(expected));
        }
        System.out.println("PublicFeedCycle: 10 existing checks and 8 widget failure combinations passed");
    }
}
