package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.Objects;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.PreparedMatrix;

/**
 * Implements AES MixColumns and InvMixColumns
 * using interchangeable matrix multiplication strategies.
 */
public final class MixColumns {

    private final PreparedMatrix forwardMatrix;
    private final PreparedMatrix inverseMatrix;

    public MixColumns(MatrixMultiplier multiplier) {
        Objects.requireNonNull(multiplier, "multiplier");

        this.forwardMatrix = multiplier.prepareCirculant(
            new int[]{0x02, 0x01, 0x01, 0x03}
        );

        this.inverseMatrix = multiplier.prepareCirculant(
            new int[]{0x0E, 0x09, 0x0D, 0x0B}
        );
    }

    public int[] mixColumn(int[] column) {
        return forwardMatrix.multiply(column);
    }

    public int[] inverseMixColumn(int[] column) {
        return inverseMatrix.multiply(column);
    }
}