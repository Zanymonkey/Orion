package org.orion.radar;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

public final class HistoryInputCheck {
    public static void main(String[] args) throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 15);
        require(HistoryInput.decode("\ufeffcours \u00e9".getBytes(StandardCharsets.UTF_8)).equals("cours \u00e9"));
        require(HistoryInput.decode("cours".getBytes(StandardCharsets.UTF_8)).equals("cours"));
        require(HistoryInput.sessionDate("2026-12-15", today).equals(today));
        require(HistoryInput.sessionDate("2024-02-29", today).equals(LocalDate.of(2024, 2, 29)));
        for (String invalid : new String[]{"2026-12-16", "0000-01-01", "2026-02-29", "2026-1-01", " 2026-01-01"}) {
            reject(() -> HistoryInput.sessionDate(invalid, today));
        }
        reject(() -> HistoryInput.decode(new byte[]{(byte) 0xff}));
        reject(() -> HistoryInput.decode(new byte[]{(byte) 0xc3}));
        System.out.println("OHLC input: 4 positive checks, 7 rejection cases");
    }

    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Valid input refused");
    }
    private static void reject(Checked action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Invalid input accepted");
        } catch (IOException expected) { /* Required. */ }
    }
    private interface Checked { void run() throws IOException; }
}
