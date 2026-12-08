package io.github.bagpiper1458.cryptoflow.crypto.gcm;

import java.security.GeneralSecurityException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Random;

import javax.crypto.AEADBadTagException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesGcmCipherTest {

    private final AesGcmCipher cipher = new AesGcmCipher();

    private static final byte[] KEY =
        HexFormat.of().parseHex(
            "000102030405060708090a0b0c0d0e0f"
        );

    private static final byte[] AAD =
        "cryptoflow-test".getBytes(StandardCharsets.UTF_8);

    @ParameterizedTest(name = "Plaintext size: {0}")
    @ValueSource(ints = {0, 1, 16, 1024})
    void shouldEncryptAndDecryptVariableLengthData(
        int length
    ) throws GeneralSecurityException {

        byte[] plaintext = new byte[length];
        new Random(42L).nextBytes(plaintext);

        byte[] payload =
            cipher.encrypt(KEY, plaintext, AAD);

        assertEquals(
            length
                + AesGcmCipher.NONCE_SIZE
                + AesGcmCipher.TAG_SIZE,
            payload.length
        );

        assertArrayEquals(
            plaintext,
            cipher.decrypt(KEY, payload, AAD)
        );
    }

    @Test
    void shouldDecryptKnownAnswer()
        throws GeneralSecurityException {

        byte[] key = new byte[16];

        byte[] payload = HexFormat.of().parseHex(
            "000000000000000000000000"
          + "0388dace60b6a392f328c2b971b2fe78"
          + "ab6e47d42cec13bdf53a67b21257bddf"
        );

        assertArrayEquals(
            new byte[16],
            cipher.decrypt(key, payload, new byte[0])
        );
    }

    @ParameterizedTest(name = "Tampered byte index: {0}")
    @ValueSource(ints = {0, 12, 43})
    void shouldRejectTamperedPayload(
        int index
    ) throws GeneralSecurityException {

        byte[] payload = cipher.encrypt(
            KEY,
            new byte[16],
            AAD
        );

        payload[index] ^= 0x01;

        assertThrows(
            AEADBadTagException.class,
            () -> cipher.decrypt(KEY, payload, AAD)
        );
    }

    @Test
    void shouldRejectIncorrectKey()
        throws GeneralSecurityException {

        byte[] payload = cipher.encrypt(
            KEY,
            new byte[16],
            AAD
        );

        byte[] wrongKey = KEY.clone();
        wrongKey[0] ^= 0x01;

        assertThrows(
            AEADBadTagException.class,
            () -> cipher.decrypt(wrongKey, payload, AAD)
        );
    }

    @Test
    void shouldRejectIncorrectAad()
        throws GeneralSecurityException {

        byte[] payload = cipher.encrypt(
            KEY,
            new byte[16],
            AAD
        );

        byte[] wrongAad = AAD.clone();
        wrongAad[0] ^= 0x01;

        assertThrows(
            AEADBadTagException.class,
            () -> cipher.decrypt(KEY, payload, wrongAad)
        );
    }

    @Test
    void shouldRejectInvalidInputs() {

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.encrypt(
                null, new byte[16], AAD
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.encrypt(
                new byte[15], new byte[16], AAD
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.encrypt(KEY, null, AAD)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.encrypt(
                KEY, new byte[16], null
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.decrypt(
                new byte[15], new byte[28], AAD
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.decrypt(KEY, null, AAD)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.decrypt(
                KEY, new byte[27], AAD
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> cipher.decrypt(
                KEY, new byte[28], null
            )
        );
    }

    @Test
    void shouldPreserveInputs()
        throws GeneralSecurityException {

        byte[] key = KEY.clone();

        byte[] plaintext =
            "Hello, CryptoFlow!".getBytes(
                StandardCharsets.UTF_8
            );

        byte[] aad = AAD.clone();

        byte[] keySnapshot = key.clone();
        byte[] plaintextSnapshot = plaintext.clone();
        byte[] aadSnapshot = aad.clone();

        byte[] payload =
            cipher.encrypt(key, plaintext, aad);

        byte[] payloadSnapshot = payload.clone();

        byte[] restored =
            cipher.decrypt(key, payload, aad);

        assertArrayEquals(plaintextSnapshot, restored);
        assertArrayEquals(keySnapshot, key);
        assertArrayEquals(plaintextSnapshot, plaintext);
        assertArrayEquals(aadSnapshot, aad);
        assertArrayEquals(payloadSnapshot, payload);
    }
}