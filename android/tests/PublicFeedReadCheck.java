package org.orion.radar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class PublicFeedReadCheck {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static void reject(IoAction action) throws Exception {
        try { action.run(); } catch (IOException expected) { return; }
        throw new AssertionError("Expected rejected read");
    }
    interface IoAction { void run() throws Exception; }
    public static void main(String[] args) throws Exception {
        AtomicBoolean active = new AtomicBoolean(true);
        AtomicLong clock = new AtomicLong(0);
        byte[] buffer = new byte[8];
        try (PublicFeedRead read = new PublicFeedRead(new ByteArrayInputStream(new byte[]{1, 2}), active::get, clock::get, 10)) {
            check(read.read() == 1);
            check(read.read(buffer) == 1 && buffer[0] == 2);
            check(read.read(buffer) == -1);
        }
        for (int result : new int[]{-1, 1}) {
            clock.set(0);
            InputStream late = new InputStream() {
                @Override public int read() { clock.set(10); return result; }
                @Override public int read(byte[] b, int off, int len) { clock.set(10); return result; }
            };
            PublicFeedRead read = new PublicFeedRead(late, active::get, clock::get, 10);
            reject(read::read);
            clock.set(0);
            reject(() -> read.read(buffer));
        }
        clock.set(0);
        InputStream cancelled = new InputStream() {
            @Override public int read() { active.set(false); return -1; }
        };
        PublicFeedRead read = new PublicFeedRead(cancelled, active::get, clock::get, 10);
        reject(read::read);
        reject(() -> read.read(buffer));
        active.set(true);
        InputStream stalled = new InputStream() {
            @Override public int read() { return -1; }
            @Override public int read(byte[] b, int off, int len) { return 0; }
        };
        PublicFeedRead zero = new PublicFeedRead(stalled, active::get, clock::get, 10);
        check(zero.read(buffer, 0, 0) == 0);
        reject(() -> zero.read(buffer));
        Thread.currentThread().interrupt();
        try { reject(zero::read); } finally { Thread.interrupted(); }
        System.out.println("PublicFeedRead: 12 checks passed");
    }
}
