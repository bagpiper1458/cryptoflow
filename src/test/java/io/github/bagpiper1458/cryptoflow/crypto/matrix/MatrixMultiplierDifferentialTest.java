package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import java.util.Random;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class MatrixMultiplierDifferentialTest {

    private static final long RANDOM_SEED = 42L;
    private static final int MATRIX_CASES = 20;
    private static final int VECTORS_PER_MATRIX = 3;

    private final MatrixMultiplier naive =
        new NaiveMatrixMultiplier();

    private final MatrixMultiplier dynamic =
        new DynamicMatrixMultiplier();

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4, 8, 16, 32, 64, 128})
    void shouldMatchNaiveForRandomToeplitzMatrices(int size) {
        Random random = new Random(RANDOM_SEED + size);

        for (int i = 0; i < MATRIX_CASES; i++) {
            int[] firstColumn = randomVector(random, size);
            int[] firstRow = randomVector(random, size);

            firstRow[0] = firstColumn[0];

            PreparedMatrix expected = naive.prepareToeplitz(
                firstColumn,
                firstRow
            );

            PreparedMatrix actual = dynamic.prepareToeplitz(
                firstColumn,
                firstRow
            );

            compareResults(
                expected,
                actual,
                random,
                "Toeplitz, size=" + size + ", matrixCase=" + i
            );
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 4, 8, 16, 32, 64, 128})
    void shouldMatchNaiveForRandomCirculantMatrices(int size) {
        Random random = new Random(RANDOM_SEED + size);

        for (int i = 0; i < MATRIX_CASES; i++) {
            int[] firstColumn = randomVector(random, size);

            PreparedMatrix expected = naive.prepareCirculant(
                firstColumn
            );

            PreparedMatrix actual = dynamic.prepareCirculant(
                firstColumn
            );

            compareResults(
                expected,
                actual,
                random,
                "Circulant, size=" + size + ", matrixCase=" + i
            );
        }
    }

    private static void compareResults(
        PreparedMatrix expected,
        PreparedMatrix actual,
        Random random,
        String context
    ) {
        for (int i = 0; i < VECTORS_PER_MATRIX; i++) {
            int[] vector = randomVector(random, expected.size());

            assertArrayEquals(
                expected.multiply(vector.clone()),
                actual.multiply(vector.clone()),
                context + ", vectorCase=" + i
            );
        }
    }

    private static int[] randomVector(Random random, int size) {
        int[] vector = new int[size];

        for (int i = 0; i < size; i++) {
            vector[i] = random.nextInt(256);
        }

        return vector;
    }
}