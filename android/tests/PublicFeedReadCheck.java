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
        for (int result : new int[]{-2, 256, Integer.MAX_VALUE}) {
            InputStream invalid = new InputStream() {
                @Override public int read() { return result; }
            };
            PublicFeedRead guarded = new PublicFeedRead(invalid, active::get, clock::get, 10);
            reject(guarded::read);
        }
        for (int result : new int[]{-2, 5, Integer.MAX_VALUE}) {
            InputStream invalid = new InputStream() {
                @Override public int read() { return -1; }
                @Override public int read(byte[] b, int off, int len) { return result; }
            };
            PublicFeedRead guarded = new PublicFeedRead(invalid, active::get, clock::get, 10);
            reject(() -> guarded.read(buffer, 2, 4));
        }
        try (PublicFeedRead valid = new PublicFeedRead(new ByteArrayInputStream(new byte[]{(byte) 255, 2, 3}), active::get, clock::get, 10)) {
            check(valid.read() == 255);
            check(valid.read(buffer, 2, 2) == 2 && buffer[2] == 2 && buffer[3] == 3);
            check(valid.read(buffer) == -1);
        }
        // The same acceptance clock applies before/after HTTP status and decoding.
        clock.set(9);
        PublicFeedRead.checkDeadline(active::get, clock::get, 10);
        clock.set(10);
        reject(() -> PublicFeedRead.checkDeadline(active::get, clock::get, 10));
        clock.set(0);
        active.set(false);
        reject(() -> PublicFeedRead.checkDeadline(active::get, clock::get, 10));
        active.set(true);
        Thread.currentThread().interrupt();
        try { reject(() -> PublicFeedRead.checkDeadline(active::get, clock::get, 10)); }
        finally { Thread.interrupted(); }
        PublicFeedRead.checkDeadline(active::get, clock::get, 10);
        System.out.println("PublicFeedRead: 21 read checks and 5 acceptance checkpoints passed");
    }
}
