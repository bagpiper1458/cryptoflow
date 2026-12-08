package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.Arrays;

import io.github.bagpiper1458.cryptoflow.crypto.GaloisField;

/**
 * Represents an immutable AES-128 key schedule.
 */
final class AesKeySchedule {

    static final int ROUNDS = 10;

    private static final int KEY_SIZE = 16;
    private static final int WORD_SIZE = 4;
    private static final int EXPANDED_KEY_SIZE =
        KEY_SIZE * (ROUNDS + 1);

    private final byte[] expandedKey;

    AesKeySchedule(byte[] key) {
        if (key == null || key.length != KEY_SIZE) {
            throw new IllegalArgumentException(
                "AES-128 key must contain exactly 16 bytes"
            );
        }

        this.expandedKey = expandKey(key);
    }

    byte[] roundKey(int round) {
        if (round < 0 || round > ROUNDS) {
            throw new IllegalArgumentException(
                "Round must be between 0 and 10"
            );
        }

        int offset = round * KEY_SIZE;

        return Arrays.copyOfRange(
            expandedKey,
            offset,
            offset + KEY_SIZE
        );
    }

    private static byte[] expandKey(byte[] key) {
        byte[] expanded = Arrays.copyOf(
            key,
            EXPANDED_KEY_SIZE
        );

        int[] temp = new int[WORD_SIZE];
        int rcon = 0x01;

        for (int offset = KEY_SIZE;
                offset < EXPANDED_KEY_SIZE;
                offset += WORD_SIZE) {

            // Copy the previous word.
            for (int i = 0; i < WORD_SIZE; i++) {
                temp[i] = Byte.toUnsignedInt(
                    expanded[offset - WORD_SIZE + i]
                );
            }

            // Apply the key schedule core every four words.
            if (offset % KEY_SIZE == 0) {
                rotateWord(temp);
                substituteWord(temp);

                temp[0] ^= rcon;
                rcon = GaloisField.xtime(rcon);
            }

            // XOR with the word four positions earlier.
            for (int i = 0; i < WORD_SIZE; i++) {
                expanded[offset + i] = (byte) (
                    Byte.toUnsignedInt(
                        expanded[offset - KEY_SIZE + i]
                    ) ^ temp[i]
                );
            }
        }

        return expanded;
    }

    private static void rotateWord(int[] word) {
        int first = word[0];

        for (int i = 0; i < WORD_SIZE - 1; i++) {
            word[i] = word[i + 1];
        }

        word[WORD_SIZE - 1] = first;
    }

    private static void substituteWord(int[] word) {
        for (int i = 0; i < WORD_SIZE; i++) {
            word[i] = AesSBox.substitute(word[i]);
        }
    }
}