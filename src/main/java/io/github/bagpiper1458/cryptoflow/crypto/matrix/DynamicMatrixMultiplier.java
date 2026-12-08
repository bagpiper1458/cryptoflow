package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import io.github.bagpiper1458.cryptoflow.crypto.GaloisField;

/**
 * Implements recursive Dynamic Multiplication for
 * structured matrices over GF(2^8).
 */
public final class DynamicMatrixMultiplier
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

        int n = firstColumn.length;

        int[] diagonals = new int[2 * n - 1];

        for (int i = 1; i < n; i++) {
            diagonals[n - 1 - i] = firstRow[i];
        }

        System.arraycopy(
            firstColumn, 0,
            diagonals, n - 1, n
        );

        return new DynamicPreparedMatrix(
            compile(diagonals, n)
        );
    }

    @Override
    public PreparedMatrix prepareCirculant(
        int[] firstColumn
    ) {
        MatrixValidation.validateCoefficients(firstColumn);

        int n = firstColumn.length;
        int[] diagonals = new int[2 * n - 1];

        System.arraycopy(
            firstColumn, 1,
            diagonals, 0, n - 1
        );

        System.arraycopy(
            firstColumn, 0,
            diagonals, n - 1, n
        );

        return new DynamicPreparedMatrix(
            compile(diagonals, n)
        );
    }

    private record Node(
        int size,
        int coefficient,
        Node f,
        Node g,
        Node h
    ) {}

    private static Node compile(int[] d, int n) {
        if (n == 1) {
            return new Node(
                1, d[0], null, null, null
            );
        }

        int half = n / 2;

        int[] a0 = new int[n - 1];
        int[] g = new int[n - 1];
        int[] h = new int[n - 1];

        for (int i = 0; i < n - 1; i++) {
            a0[i] = d[half + i];
            g[i] = a0[i] ^ d[i];
            h[i] = a0[i] ^ d[n + i];
        }

        return new Node(
            n,
            0,
            compile(a0, half),
            compile(g, half),
            compile(h, half)
        );
    }

    private static void evaluate(
        Node node,
        int[] x,
        int xOffset,
        int[] result,
        int resultOffset,
        int[] scratch,
        int scratchOffset
    ) {
        if (node.size() == 1) {
            result[resultOffset] = GaloisField.multiply(
                node.coefficient(),
                x[xOffset]
            );

            return;
        }

        int half = node.size() / 2;

        int mixedOffset = scratchOffset;
        int fOffset = scratchOffset + half;
        int childOffset = scratchOffset + node.size();

        // Compute x0 XOR x1.
        for (int i = 0; i < half; i++) {
            scratch[mixedOffset + i] =
                x[xOffset + i]
                ^ x[xOffset + half + i];
        }

        // F = A0 * (x0 XOR x1)
        evaluate(
            node.f(),
            scratch, mixedOffset,
            scratch, fOffset,
            scratch, childOffset
        );

        // G = (A0 XOR A1) * x1
        evaluate(
            node.g(),
            x, xOffset + half,
            result, resultOffset,
            scratch, childOffset
        );

        // H = (A0 XOR A2) * x0
        evaluate(
            node.h(),
            x, xOffset,
            result, resultOffset + half,
            scratch, childOffset
        );

        // Combine F XOR G and F XOR H.
        for (int i = 0; i < half; i++) {
            result[resultOffset + i] ^=
                scratch[fOffset + i];

            result[resultOffset + half + i] ^=
                scratch[fOffset + i];
        }
    }

    private static final class DynamicPreparedMatrix
            implements PreparedMatrix {

        private final Node root;

        private DynamicPreparedMatrix(Node root) {
            this.root = root;
        }

        @Override
        public int size() {
            return root.size();
        }

        @Override
        public int[] multiply(int[] vector) {
            MatrixValidation.validateVector(vector, size());

            int[] result = new int[size()];
            int[] scratch = new int[2 * size() - 2];

            evaluate(
                root,
                vector, 0,
                result, 0,
                scratch, 0
            );

            return result;
        }
    }
}