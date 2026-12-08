package io.github.bagpiper1458.cryptoflow.crypto.matrix;

/**
 * Provides shared input validation for structured
 * matrix-vector multiplication.
 */
final class MatrixValidation {

    private static final int MAX_FIELD_ELEMENT = 0xFF;

    private MatrixValidation() {
    }

    static void validateToeplitz(
        int[] firstColumn,
        int[] firstRow
    ) {
        validateCoefficients(firstColumn);
        validateCoefficients(firstRow);

        if (firstColumn.length != firstRow.length) {
            throw new IllegalArgumentException(
                "Row and column lengths must match"
            );
        }

        if (firstColumn[0] != firstRow[0]) {
            throw new IllegalArgumentException(
                "Row and column must share the same first element"
            );
        }
    }

    static void validateCoefficients(int[] values) {
        if (values == null) {
            throw new IllegalArgumentException(
                "Matrix coefficients must not be null"
            );
        }

        int n = values.length;

        if (n == 0 || (n & (n - 1)) != 0) {
            throw new IllegalArgumentException(
                "Matrix size must be a positive power of two"
            );
        }

        validateElements(values);
    }

    static void validateVector(
        int[] vector,
        int expectedSize
    ) {
        if (vector == null || vector.length != expectedSize) {
            throw new IllegalArgumentException(
                "Vector length must match matrix size"
            );
        }

        validateElements(vector);
    }

    private static void validateElements(int[] values) {
        for (int value : values) {
            if (value < 0 || value > MAX_FIELD_ELEMENT) {
                throw new IllegalArgumentException(
                    "Field elements must be between 0 and 255"
                );
            }
        }
    }
}