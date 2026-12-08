package io.github.bagpiper1458.cryptoflow.crypto.matrix;

/**
 * Defines preparation strategies for structured
 * matrix-vector multiplication over GF(2^8).
 *
 * Matrix dimensions must be positive powers of two.
 * All field elements must be between 0 and 255.
 *
 * Implementations must not modify input arrays.
 * Prepared matrices must remain unaffected by subsequent
 * modifications to the original coefficient arrays.
 */
public interface MatrixMultiplier {

    /**
     * Prepares a square Toeplitz matrix.
     *
     * @param firstColumn the first column of the matrix
     * @param firstRow the first row of the matrix
     * @return a reusable prepared matrix
     * @throws IllegalArgumentException if either array is null,
     *         dimensions are invalid, field elements are out of
     *         range, or the first elements do not match
     */
    PreparedMatrix prepareToeplitz(
        int[] firstColumn,
        int[] firstRow
    );

    /**
     * Prepares a square circulant matrix from its first column.
     *
     * Matrix entries follow C[i][j] = c[(i - j) mod N].
     *
     * @param firstColumn the first column of the matrix
     * @return a reusable prepared matrix
     * @throws IllegalArgumentException if the array is null,
     *         its dimension is invalid, or any field element
     *         is out of range
     */
    PreparedMatrix prepareCirculant(int[] firstColumn);
}