package org.orion.radar;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

final class PositionBackupCrypto {
    private static final byte[] MAGIC = {'O', 'R', 'I', 'O', 'N', 'P', 'B', 1};
    private static final int SALT_SIZE = 16, NONCE_SIZE = 12, TAG_SIZE = 16;
    private static final int HEADER_SIZE = MAGIC.length + SALT_SIZE + NONCE_SIZE;
    private static final int MAX_FILE = 256 * 1024;
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PositionBackupCrypto() {}

    static byte[] read(InputStream input) throws IOException {
        if (input == null) throw new IOException("Fichier indisponible.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        while (true) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("Lecture interrompue.");
            int n = input.read(buffer);
            if (Thread.currentThread().isInterrupted()) throw new IOException("Lecture interrompue.");
            if (n == -1) return out.toByteArray();
            if (n <= 0 || n > buffer.length) throw new IOException("Lecture sans progression ou invalide.");
            if (n > MAX_FILE - out.size()) throw new IOException("Sauvegarde trop volumineuse.");
            out.write(buffer, 0, n);
        }
    }

    static boolean matchesWritten(InputStream input, byte[] expected) throws IOException {
        return Arrays.equals(expected, read(input));
    }

    static byte[] encrypt(byte[] data, char[] password) throws GeneralSecurityException {
        if (data.length > MAX_FILE - HEADER_SIZE - TAG_SIZE || data.length == 0)
            throw new GeneralSecurityException("Taille de sauvegarde invalide.");
        byte[] salt = new byte[SALT_SIZE], nonce = new byte[NONCE_SIZE];
        RANDOM.nextBytes(salt);
        RANDOM.nextBytes(nonce);
        byte[] header = ByteBuffer.allocate(HEADER_SIZE).put(MAGIC).put(salt).put(nonce).array();
        byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, header, password).doFinal(data);
        return ByteBuffer.allocate(header.length + encrypted.length).put(header).put(encrypted).array();
    }

    static byte[] decrypt(byte[] data, char[] password) throws GeneralSecurityException {
        if (data.length <= HEADER_SIZE + TAG_SIZE || data.length > MAX_FILE
                || !Arrays.equals(MAGIC, Arrays.copyOf(data, MAGIC.length)))
            throw new GeneralSecurityException("Format de sauvegarde inconnu.");
        byte[] header = Arrays.copyOf(data, HEADER_SIZE);
        return cipher(Cipher.DECRYPT_MODE, header, password)
                .doFinal(data, HEADER_SIZE, data.length - HEADER_SIZE);
    }

    private static Cipher cipher(int operation, byte[] header, char[] password) throws GeneralSecurityException {
        if (password == null || password.length < 12 || password.length > 256)
            throw new GeneralSecurityException("Phrase secrète invalide.");
        byte[] salt = Arrays.copyOfRange(header, MAGIC.length, MAGIC.length + SALT_SIZE);
        byte[] nonce = Arrays.copyOfRange(header, MAGIC.length + SALT_SIZE, HEADER_SIZE);
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        byte[] key = null;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(operation, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_SIZE * 8, nonce));
            cipher.updateAAD(header);
            return cipher;
        } finally {
            spec.clearPassword();
            if (key != null) Arrays.fill(key, (byte) 0);
        }
    }
}
