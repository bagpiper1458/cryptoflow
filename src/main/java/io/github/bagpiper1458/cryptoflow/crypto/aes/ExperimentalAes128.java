package io.github.bagpiper1458.cryptoflow.crypto.aes;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;

/**
 * Implements experimental AES-128 single-block encryption
 * and decryption using interchangeable MixColumns strategies.
 *
 * Intended for research and benchmarking only.
 * Not suitable for production cryptographic operations.
 */
public final class ExperimentalAes128 {

    public static final int BLOCK_SIZE = 16;
    public static final int KEY_SIZE = 16;

    private final AesKeySchedule keySchedule;
    private final MixColumns mixColumns;

    public ExperimentalAes128(
        byte[] key,
        MatrixMultiplier multiplier
    ) {
        this.keySchedule = new AesKeySchedule(key);
        this.mixColumns = new MixColumns(multiplier);
    }

    public byte[] encryptBlock(byte[] plaintext) {
        AesState state = new AesState(plaintext);

        state.addRoundKey(keySchedule.roundKey(0));

        // Main rounds.
        for (int round = 1;
                round < AesKeySchedule.ROUNDS;
                round++) {

            state.subBytes();
            state.shiftRows();
            state.mixColumns(mixColumns);
            state.addRoundKey(
                keySchedule.roundKey(round)
            );
        }

        // Final round: no MixColumns.
        state.subBytes();
        state.shiftRows();
        state.addRoundKey(
            keySchedule.roundKey(AesKeySchedule.ROUNDS)
        );

        return state.toByteArray();
    }

    public byte[] decryptBlock(byte[] ciphertext) {
        AesState state = new AesState(ciphertext);

        state.addRoundKey(
            keySchedule.roundKey(AesKeySchedule.ROUNDS)
        );

        // Main inverse rounds.
        for (int round = AesKeySchedule.ROUNDS - 1;
                round > 0;
                round--) {

            state.inverseShiftRows();
            state.inverseSubBytes();
            state.addRoundKey(
                keySchedule.roundKey(round)
            );
            state.inverseMixColumns(mixColumns);
        }

        // Final inverse round: no InvMixColumns.
        state.inverseShiftRows();
        state.inverseSubBytes();
        state.addRoundKey(keySchedule.roundKey(0));

        return state.toByteArray();
    }
}