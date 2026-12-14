package org.orion.radar;

import java.io.ByteArrayInputStream;
import java.io.IOException;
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
        System.out.println("8 encrypted backup checks passed");
    }
}
