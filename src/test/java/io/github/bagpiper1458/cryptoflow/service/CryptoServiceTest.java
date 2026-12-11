package io.github.bagpiper1458.cryptoflow.service;

import java.nio.charset.StandardCharsets;

import javax.crypto.AEADBadTagException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;

import static org.junit.jupiter.api.Assertions.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;

import static org.mockito.Mockito.mock;
/**
 * Tests cryptographic service behavior without starting Spring.
 */
class CryptoServiceTest {

    private CryptoService cryptoService;

    // Test-only key and input data.
    private final byte[] key = new byte[16];

    private final byte[] plaintext =
        "Hello, CryptoFlow!".getBytes(StandardCharsets.UTF_8);

    private final byte[] aad =
        "cryptoflow-test".getBytes(StandardCharsets.UTF_8);

    private final CryptoOperationRepository repository =
        mock(CryptoOperationRepository.class);

    @BeforeEach
    void setUp() {
        cryptoService =new CryptoService(new AesGcmCipher(), repository);
    }

    @Test
    void shouldEncryptAndDecryptPlaintext() throws Exception {
        byte[] payload = cryptoService.encrypt(
            1L, key, plaintext, aad
        );

        byte[] decrypted = cryptoService.decrypt(
            1L, key, payload, aad
        );

        assertArrayEquals(plaintext, decrypted);
    }

    @Test
    void shouldSupportEmptyPlaintext() throws Exception {
        byte[] emptyPlaintext = new byte[0];

        byte[] payload = cryptoService.encrypt(
            1L, key, emptyPlaintext, aad
        );

        byte[] decrypted = cryptoService.decrypt(
            1L, key, payload, aad
        );

        assertEquals(28, payload.length);
        assertArrayEquals(emptyPlaintext, decrypted);
    }

    @Test
    void shouldRejectTamperedPayload() throws Exception {
        byte[] payload = cryptoService.encrypt(
            1L, key, plaintext, aad
        );

        payload[payload.length - 1] ^= 0x01;

        assertThrows(
            AEADBadTagException.class,
            () -> cryptoService.decrypt(1L, key, payload, aad)
        );
    }

    @Test
    void shouldRejectIncorrectAssociatedData() throws Exception {
        byte[] payload = cryptoService.encrypt(
            1L, key, plaintext, aad
        );

        byte[] incorrectAad =
            "incorrect-aad".getBytes(StandardCharsets.UTF_8);

        assertThrows(
            AEADBadTagException.class,
            () -> cryptoService.decrypt(
                1L, key, payload, incorrectAad
            )
        );
    }

    @Test
    void shouldRejectInvalidKeyLength() {
        byte[] invalidKey = new byte[15];

        assertThrows(
            IllegalArgumentException.class,
            () -> cryptoService.encrypt(
                1L, invalidKey, plaintext, aad
            )
        );
    }
}