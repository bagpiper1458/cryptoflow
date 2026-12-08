package io.github.bagpiper1458.cryptoflow.crypto.gcm;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Provides AES-128-GCM authenticated encryption
 * using Java Cryptography Architecture.
 *
 * Payload format:
 * [12-byte nonce][ciphertext][16-byte authentication tag]
 *
 * Callers are responsible for secure key management
 * and enforcing per-key encryption limits.
 */
public final class AesGcmCipher {

    private static final String TRANSFORMATION =
        "AES/GCM/NoPadding";

    private static final String ALGORITHM = "AES";

    public static final int KEY_SIZE = 16;
    public static final int NONCE_SIZE = 12;
    public static final int TAG_SIZE = 16;

    private static final int TAG_BITS = TAG_SIZE * 8;

    private final SecureRandom secureRandom =
        new SecureRandom();

    public byte[] encrypt(
        byte[] key,
        byte[] plaintext,
        byte[] aad
    ) throws GeneralSecurityException {

        validateKey(key);
        validateBytes(plaintext, "plaintext");
        validateBytes(aad, "aad");

        byte[] nonce = new byte[NONCE_SIZE];
        secureRandom.nextBytes(nonce);

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);

        cipher.init(
            Cipher.ENCRYPT_MODE,
            new SecretKeySpec(key, ALGORITHM),
            new GCMParameterSpec(TAG_BITS, nonce)
        );

        cipher.updateAAD(aad);

        byte[] encrypted = cipher.doFinal(plaintext);

        byte[] payload = Arrays.copyOf(
            nonce,
            NONCE_SIZE + encrypted.length
        );

        System.arraycopy(
            encrypted, 0,
            payload, NONCE_SIZE,
            encrypted.length
        );

        return payload;
    }

    public byte[] decrypt(
        byte[] key,
        byte[] payload,
        byte[] aad
    ) throws GeneralSecurityException {

        validateKey(key);
        validateBytes(payload, "payload");
        validateBytes(aad, "aad");

        if (payload.length < NONCE_SIZE + TAG_SIZE) {
            throw new IllegalArgumentException(
                "Encrypted payload is too short"
            );
        }

        byte[] nonce = Arrays.copyOfRange(
            payload, 0, NONCE_SIZE
        );

        Cipher cipher = Cipher.getInstance(TRANSFORMATION);

        cipher.init(
            Cipher.DECRYPT_MODE,
            new SecretKeySpec(key, ALGORITHM),
            new GCMParameterSpec(TAG_BITS, nonce)
        );

        cipher.updateAAD(aad);

        return cipher.doFinal(
            payload,
            NONCE_SIZE,
            payload.length - NONCE_SIZE
        );
    }

    private static void validateKey(byte[] key) {
        if (key == null || key.length != KEY_SIZE) {
            throw new IllegalArgumentException(
                "AES-128 key must contain exactly 16 bytes"
            );
        }
    }

    private static void validateBytes(
        byte[] data,
        String name
    ) {
        if (data == null) {
            throw new IllegalArgumentException(
                name + " must not be null"
            );
        }
    }
}