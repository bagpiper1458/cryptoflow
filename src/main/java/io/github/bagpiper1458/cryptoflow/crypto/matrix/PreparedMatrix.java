package io.github.bagpiper1458.cryptoflow.crypto.matrix;

/**
 * Represents a prepared structured matrix over GF(2^8).
 *
 * A prepared matrix can be reused for multiplication
 * with different input vectors.
 */
public interface PreparedMatrix {

    /**
     * Returns the dimension of the square matrix.
     *
     * @return the matrix dimension
     */
    int size();

    /**
     * Multiplies the prepared matrix by a vector.
     *
     * This operation must not modify the input vector
     * or the stored matrix coefficients.
     *
     * Each invocation returns an independent result array.
     *
     * @param vector the input vector with length equal to size()
     * @return a newly allocated result vector
     * @throws IllegalArgumentException if the vector is null,
     *         its length does not match the matrix dimension,
     *         or any field element is outside the range 0-255
     */
    int[] multiply(int[] vector);
}