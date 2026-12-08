package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Random;
import java.util.stream.Stream;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExperimentalAes128Test {

    private static final String KEY =
        "000102030405060708090a0b0c0d0e0f";

    private static final String PLAINTEXT =
        "00112233445566778899aabbccddeeff";

    private static final String CIPHERTEXT =
        "69c4e0d86a7b0430d8cdb78070b4c55a";

    private static final long RANDOM_SEED = 42L;
    private static final int KEY_CASES = 32;
    private static final int BLOCKS_PER_KEY = 4;

    static Stream<Arguments> multipliers() {
        return Stream.of(
            Arguments.of(
                "Naive", new NaiveMatrixMultiplier()
            ),
            Arguments.of(
                "Dynamic", new DynamicMatrixMultiplier()
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldEncryptKnownAnswer(
        String name,
        MatrixMultiplier multiplier
    ) {
        ExperimentalAes128 aes =
            new ExperimentalAes128(hex(KEY), multiplier);

        assertArrayEquals(
            hex(CIPHERTEXT),
            aes.encryptBlock(hex(PLAINTEXT))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldDecryptKnownAnswer(
        String name,
        MatrixMultiplier multiplier
    ) {
        ExperimentalAes128 aes =
            new ExperimentalAes128(hex(KEY), multiplier);

        assertArrayEquals(
            hex(PLAINTEXT),
            aes.decryptBlock(hex(CIPHERTEXT))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldMatchJcaForRandomBlocks(
        String name,
        MatrixMultiplier multiplier
    ) throws GeneralSecurityException {

        Random random = new Random(RANDOM_SEED);

        for (int k = 0; k < KEY_CASES; k++) {

            byte[] key = new byte[16];
            random.nextBytes(key);

            ExperimentalAes128 aes =
                new ExperimentalAes128(key, multiplier);

            SecretKeySpec secretKey =
                new SecretKeySpec(key, "AES");

            Cipher encryptor =
                Cipher.getInstance("AES/ECB/NoPadding");

            Cipher decryptor =
                Cipher.getInstance("AES/ECB/NoPadding");

            encryptor.init(
                Cipher.ENCRYPT_MODE, secretKey
            );

            decryptor.init(
                Cipher.DECRYPT_MODE, secretKey
            );

            for (int b = 0; b < BLOCKS_PER_KEY; b++) {

                byte[] plaintext = new byte[16];
                random.nextBytes(plaintext);

                byte[] expectedCiphertext =
                    encryptor.doFinal(plaintext);

                byte[] actualCiphertext =
                    aes.encryptBlock(plaintext);

                String context = name
                    + ", keyCase=" + k
                    + ", blockCase=" + b;

                assertArrayEquals(
                    expectedCiphertext,
                    actualCiphertext,
                    context + ", encryption"
                );

                assertArrayEquals(
                    decryptor.doFinal(expectedCiphertext),
                    aes.decryptBlock(expectedCiphertext),
                    context + ", decryption"
                );
            }
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldRejectInvalidKeys(
        String name,
        MatrixMultiplier multiplier
    ) {
        assertThrows(
            IllegalArgumentException.class,
            () -> new ExperimentalAes128(null, multiplier)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new ExperimentalAes128(
                new byte[15], multiplier
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new ExperimentalAes128(
                new byte[24], multiplier
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new ExperimentalAes128(
                new byte[32], multiplier
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldRejectInvalidBlocks(
        String name,
        MatrixMultiplier multiplier
    ) {
        ExperimentalAes128 aes =
            new ExperimentalAes128(hex(KEY), multiplier);

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.encryptBlock(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.encryptBlock(new byte[15])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.encryptBlock(new byte[17])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.decryptBlock(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.decryptBlock(new byte[15])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> aes.decryptBlock(new byte[17])
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldPreserveInputAndOutputIndependence(
        String name,
        MatrixMultiplier multiplier
    ) {
        byte[] key = hex(KEY);
        byte[] plaintext = hex(PLAINTEXT);

        ExperimentalAes128 aes =
            new ExperimentalAes128(key, multiplier);

        assertArrayEquals(hex(KEY), key);

        key[0] = 99;

        byte[] ciphertext = aes.encryptBlock(plaintext);

        assertArrayEquals(hex(CIPHERTEXT), ciphertext);
        assertArrayEquals(hex(PLAINTEXT), plaintext);
        assertNotSame(plaintext, ciphertext);

        byte[] restored = aes.decryptBlock(ciphertext);

        assertArrayEquals(hex(PLAINTEXT), restored);
        assertArrayEquals(hex(CIPHERTEXT), ciphertext);
        assertNotSame(ciphertext, restored);

        ciphertext[0] = 99;
        restored[0] = 99;

        assertArrayEquals(
            hex(CIPHERTEXT),
            aes.encryptBlock(plaintext)
        );

        assertArrayEquals(
            hex(PLAINTEXT),
            aes.decryptBlock(hex(CIPHERTEXT))
        );
    }

    @Test
    void shouldRejectNullMultiplier() {
        assertThrows(
            NullPointerException.class,
            () -> new ExperimentalAes128(hex(KEY), null)
        );
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}