package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import io.github.bagpiper1458.cryptoflow.crypto.GaloisField;

public final class NaiveMatrixMultiplier
        implements MatrixMultiplier {

    @Override
    public PreparedMatrix prepareToeplitz(
        int[] firstColumn,
        int[] firstRow
    ) {
        MatrixValidation.validateToeplitz(
            firstColumn,
            firstRow
        );

        return new NaivePreparedMatrix(
            firstColumn,
            firstRow
        );
    }

    @Override
    public PreparedMatrix prepareCirculant(
        int[] firstColumn
    ) {
        MatrixValidation.validateCoefficients(firstColumn);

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
            MatrixValidation.validateVector(vector, size());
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