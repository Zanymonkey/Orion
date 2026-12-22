package org.orion.radar;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

final class PositionWireCheck {
    private static int checks;
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Position wire check " + (checks + 1));
        checks++;
    }
    public static void main(String[] args) {
        for (String valid : new String[]{"XPAR:TEST", "EUR", "100.0000000001", "1E-7", "2026-12-14", "Synthetic source"})
            check(valid.equals(PositionWire.requiredText(valid)));
        for (Object invalid : new Object[]{null, 100, 100L, 100.0, new BigDecimal("100.0000000001"),
                true, false, List.of("EUR"), Map.of("source", "fixture"), new Object()}) {
            boolean refused = false;
            try { PositionWire.requiredText(invalid); } catch (IllegalArgumentException expected) { refused = true; }
            check(refused);
        }
        System.out.println("Position wire: " + checks + " checks passed");
    }
}
