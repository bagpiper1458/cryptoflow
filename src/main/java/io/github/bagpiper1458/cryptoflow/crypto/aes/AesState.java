package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.Objects;

/**
 * Represents the mutable internal state of
 * an experimental AES block operation.
 *
 * Bytes are stored in column-major order.
 */
final class AesState {

    private static final int BLOCK_SIZE = 16;
    private static final int DIMENSION = 4;

    private final int[] state;

    AesState(byte[] block) {
        validateBlock(block);

        this.state = new int[BLOCK_SIZE];

        for (int i = 0; i < BLOCK_SIZE; i++) {
            state[i] = Byte.toUnsignedInt(block[i]);
        }
    }

    void subBytes() {
        for (int i = 0; i < BLOCK_SIZE; i++) {
            state[i] = AesSBox.substitute(state[i]);
        }
    }

    void inverseSubBytes() {
        for (int i = 0; i < BLOCK_SIZE; i++) {
            state[i] = AesSBox.inverseSubstitute(state[i]);
        }
    }

    void shiftRows() {
        shiftRows(false);
    }

    void inverseShiftRows() {
        shiftRows(true);
    }

    private void shiftRows(boolean inverse) {
        int[] original = state.clone();

        for (int row = 0; row < DIMENSION; row++) {
            for (int col = 0; col < DIMENSION; col++) {

                int sourceColumn = inverse
                    ? (col - row + DIMENSION) % DIMENSION
                    : (col + row) % DIMENSION;

                state[index(row, col)] =
                    original[index(row, sourceColumn)];
            }
        }
    }

    void mixColumns(MixColumns transform) {
        transformColumns(transform, false);
    }

    void inverseMixColumns(MixColumns transform) {
        transformColumns(transform, true);
    }

    private void transformColumns(
        MixColumns transform,
        boolean inverse
    ) {
        Objects.requireNonNull(transform, "transform");

        int[] column = new int[DIMENSION];

        for (int col = 0; col < DIMENSION; col++) {

            int offset = col * DIMENSION;

            System.arraycopy(
                state, offset,
                column, 0, DIMENSION
            );

            int[] result = inverse
                ? transform.inverseMixColumn(column)
                : transform.mixColumn(column);

            System.arraycopy(
                result, 0,
                state, offset, DIMENSION
            );
        }
    }

    void addRoundKey(byte[] roundKey) {
        validateBlock(roundKey);

        for (int i = 0; i < BLOCK_SIZE; i++) {
            state[i] ^= Byte.toUnsignedInt(roundKey[i]);
        }
    }

    byte[] toByteArray() {
        byte[] result = new byte[BLOCK_SIZE];

        for (int i = 0; i < BLOCK_SIZE; i++) {
            result[i] = (byte) state[i];
        }

        return result;
    }

    private static int index(int row, int col) {
        return col * DIMENSION + row;
    }

    private static void validateBlock(byte[] block) {
        if (block == null || block.length != BLOCK_SIZE) {
            throw new IllegalArgumentException(
                "AES block must contain exactly 16 bytes"
            );
        }
    }
}