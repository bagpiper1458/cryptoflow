package io.github.bagpiper1458.cryptoflow.service;

import java.security.GeneralSecurityException;
import java.util.Objects;

import org.springframework.stereotype.Service;

import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;

/**
 * Provides application-level authenticated encryption
 * and decryption operations.
 */
@Service
public class CryptoService {

    private final AesGcmCipher aesGcmCipher;

    public CryptoService(AesGcmCipher aesGcmCipher) {
        this.aesGcmCipher = Objects.requireNonNull(
            aesGcmCipher,
            "aesGcmCipher must not be null"
        );
    }

    /**
     * Encrypts plaintext using AES-128-GCM.
     *
     * @return nonce || ciphertext || authentication tag
     */
    public byte[] encrypt(
        byte[] key,
        byte[] plaintext,
        byte[] aad
    ) throws GeneralSecurityException {

        return aesGcmCipher.encrypt(key, plaintext, aad);
    }

    /**
     * Decrypts and authenticates an AES-128-GCM payload.
     */
    public byte[] decrypt(
        byte[] key,
        byte[] payload,
        byte[] aad
    ) throws GeneralSecurityException {

        return aesGcmCipher.decrypt(key, payload, aad);
    }
}