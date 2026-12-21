package org.orion.radar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public final class HistoryStreamCheck {
    public static void main(String[] args) throws Exception {
        byte[] data = new byte[8193];
        Arrays.fill(data, (byte) 42);
        require(Arrays.equals(data, HistoryInput.readBounded(new ByteArrayInputStream(data), data.length)));
        require(HistoryInput.readBounded(new ByteArrayInputStream(new byte[0]), 0).length == 0);
        reject(() -> HistoryInput.readBounded(new ByteArrayInputStream(data), data.length - 1));
        reject(() -> HistoryInput.readBounded(null, 10));
        reject(() -> HistoryInput.readBounded(new ByteArrayInputStream(data), -1));
        for (int count : new int[]{0, -2, 8193}) {
            reject(() -> HistoryInput.readBounded(stream(count, false), 20_000));
        }
        try {
            Thread.currentThread().interrupt();
            reject(() -> HistoryInput.readBounded(stream(-1, false), 10));
            require(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
        for (int count : new int[]{1, -1}) {
            try {
                reject(() -> HistoryInput.readBounded(stream(count, true), 10));
                require(Thread.currentThread().isInterrupted());
            } finally { Thread.interrupted(); }
        }
        System.out.println("OHLC stream: 5 positive checks, 9 rejection cases");
    }

    private static InputStream stream(int count, boolean interrupt) {
        return new InputStream() {
            @Override public int read() { throw new AssertionError("Unexpected single-byte read"); }
            @Override public int read(byte[] b) {
                if (interrupt) Thread.currentThread().interrupt();
                return count;
            }
        };
    }
    private static void require(boolean valid) {
        if (!valid) throw new AssertionError("Valid input refused");
    }
    private static void reject(Checked action) throws Exception {
        try { action.run(); throw new AssertionError("Invalid input accepted"); }
        catch (IOException expected) { /* Required. */ }
    }
    private interface Checked { void run() throws IOException; }
}
