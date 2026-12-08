package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import io.github.bagpiper1458.cryptoflow.crypto.GaloisField;

public final class NaiveMatrixMultiplier
        implements MatrixMultiplier {

    @Override
    public PreparedMatrix prepareToeplitz(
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
                "The first row and column must share the same first element"
            );
        }

        return new NaivePreparedMatrix(
            firstColumn,
            firstRow
        );
    }

    @Override
    public PreparedMatrix prepareCirculant(
        int[] firstColumn
    ) {
        validateCoefficients(firstColumn);

        int n = firstColumn.length;
        int[] firstRow = new int[n];

        firstRow[0] = firstColumn[0];

        for (int i = 1; i < n; i++) {
            firstRow[i] = firstColumn[n - i];
        }

        return new NaivePreparedMatrix(
            firstColumn,
            firstRow
        );
    }

    private static void validateCoefficients(int[] values) {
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

    private static void validateElements(int[] values) {
        for (int value : values) {
            if (value < 0 || value > 0xFF) {
                throw new IllegalArgumentException(
                    "Field elements must be between 0 and 255"
                );
            }
        }
    }

    private static final class NaivePreparedMatrix
            implements PreparedMatrix {

        private final int[] firstColumn;
        private final int[] firstRow;

        private NaivePreparedMatrix(
            int[] firstColumn,
            int[] firstRow
        ) {
            this.firstColumn = firstColumn.clone();
            this.firstRow = firstRow.clone();
        }

        @Override
        public int size() {
            return firstColumn.length;
        }

        @Override
        public int[] multiply(int[] vector) {
            if (vector == null || vector.length != size()) {
                throw new IllegalArgumentException(
                    "Vector length must match matrix size"
                );
            }

            validateElements(vector);

            int n = size();
            int[] result = new int[n];

            for (int i = 0; i < n; i++) {
                for (int j = 0; j < n; j++) {

                    int coefficient = i >= j
                        ? firstColumn[i - j]
                        : firstRow[j - i];

                    result[i] ^= GaloisField.multiply(
                        coefficient,
                        vector[j]
                    );
                }
            }

            return result;
        }
    }
}