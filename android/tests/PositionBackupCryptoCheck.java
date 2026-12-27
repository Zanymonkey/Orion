package org.orion.radar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;

public final class PositionBackupCryptoCheck {
    private static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }
    private static void reject(byte[] data, char[] password, String label) throws Exception {
        try {
            PositionBackupCrypto.decrypt(data, password);
            throw new AssertionError(label);
        } catch (GeneralSecurityException expected) { /* validated */ }
    }

    private static void rejectRead(InputStream input, String label) throws Exception {
        try {
            PositionBackupCrypto.read(input);
            throw new AssertionError(label);
        } catch (IOException expected) { /* validated */ }
    }

    public static void main(String[] args) throws Exception {
        char[] password = "phrase factice unique 2026".toCharArray();
        byte[] plain = "{\"format\":\"orion.positions.v1\",\"positions\":[]}".getBytes(StandardCharsets.UTF_8);
        byte[] encrypted = PositionBackupCrypto.encrypt(plain, password);
        check(!new String(encrypted, StandardCharsets.ISO_8859_1).contains("orion.positions.v1"), "Payload not cleartext");
        check(Arrays.equals(plain, PositionBackupCrypto.decrypt(
                PositionBackupCrypto.read(new ByteArrayInputStream(encrypted)), password)), "Round trip");
        check(!Arrays.equals(encrypted, PositionBackupCrypto.encrypt(plain, password)), "Fresh salt and nonce");
        reject(encrypted, "phase factice erronée 2026".toCharArray(), "Wrong password");
        byte[] modified = encrypted.clone();
        modified[modified.length - 1] ^= 1;
        reject(modified, password, "Corrupted authentication tag");
        reject(Arrays.copyOf(encrypted, 20), password, "Truncated file");
        byte[] version = encrypted.clone();
        version[7] = 2;
        reject(version, password, "Unknown version");
        try {
            PositionBackupCrypto.read(new ByteArrayInputStream(new byte[262145]));
            throw new AssertionError("Oversized input");
        } catch (IOException expected) { /* validated */ }
        check(PositionBackupCrypto.matchesWritten(new ByteArrayInputStream(encrypted), encrypted), "Exact readback");
        check(!PositionBackupCrypto.matchesWritten(new ByteArrayInputStream(modified), encrypted), "Altered readback");
        check(!PositionBackupCrypto.matchesWritten(new ByteArrayInputStream(Arrays.copyOf(encrypted, 20)), encrypted), "Short readback");
        check(!PositionBackupCrypto.matchesWritten(new ByteArrayInputStream(Arrays.copyOf(encrypted, encrypted.length + 1)), encrypted), "Trailing bytes");
        check(PositionBackupCrypto.read(new ByteArrayInputStream(new byte[262144])).length == 262144, "Exact size cap");
        rejectRead(null, "Missing stream");
        for (int invalid : new int[]{0, -2, 8193}) {
            rejectRead(new InputStream() {
                @Override public int read() { throw new AssertionError("Unexpected single byte read"); }
                @Override public int read(byte[] b) { return invalid; }
            }, "Invalid read count " + invalid);
        }
        Thread.currentThread().interrupt();
        try { rejectRead(new ByteArrayInputStream(encrypted), "Interrupted before read"); }
        finally { Thread.interrupted(); }
        try {
            rejectRead(new InputStream() {
                @Override public int read() { throw new AssertionError("Unexpected single byte read"); }
                @Override public int read(byte[] b) { Thread.currentThread().interrupt(); return -1; }
            }, "Interrupted during read");
        } finally { Thread.interrupted(); }
        System.out.println("19 encrypted backup checks passed");
    }
}
