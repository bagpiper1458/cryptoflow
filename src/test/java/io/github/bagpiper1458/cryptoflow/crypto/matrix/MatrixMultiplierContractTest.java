package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotSame;

abstract class MatrixMultiplierContractTest {

    private MatrixMultiplier multiplier;

    protected abstract MatrixMultiplier createMultiplier();

    @BeforeEach
    void setUp() {
        multiplier = createMultiplier();
    }

    @Test
    void shouldMultiplyToeplitzMatrix() {
        PreparedMatrix matrix = multiplier.prepareToeplitz(
            new int[]{0x01, 0x02},
            new int[]{0x01, 0x03}
        );

        int[] result = matrix.multiply(
            new int[]{0x04, 0x05}
        );

        assertArrayEquals(
            new int[]{0x0B, 0x0D},
            result
        );
    }

    @Test
    void shouldMultiplyAesMixColumnsMatrix() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{0x02, 0x01, 0x01, 0x03}
        );

        int[] result = matrix.multiply(
            new int[]{0xDB, 0x13, 0x53, 0x45}
        );

        assertArrayEquals(
            new int[]{0x8E, 0x4D, 0xA1, 0xBC},
            result
        );
    }

    @Test
    void shouldReturnCorrectMatrixSize() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{1, 2, 3, 4}
        );

        assertEquals(4, matrix.size());
    }

    @Test
    void shouldMultiplyIdentityMatrix() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{1, 0, 0, 0}
        );

        int[] vector = {0x57, 0x83, 0xAE, 0xFF};

        assertArrayEquals(vector, matrix.multiply(vector));
    }

    @Test
    void shouldMultiplyZeroMatrix() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{0, 0, 0, 0}
        );

        assertArrayEquals(
            new int[]{0, 0, 0, 0},
            matrix.multiply(new int[]{1, 2, 3, 4})
        );
    }

    @Test
    void shouldSupportSingleElementMatrix() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{0x57}
        );

        assertEquals(1, matrix.size());

        assertArrayEquals(
            new int[]{0xFE},
            matrix.multiply(new int[]{0x13})
        );
    }

    @Test
    void shouldRejectInvalidMatrixDimensions() {
        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareCirculant(new int[]{})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareCirculant(new int[]{1, 2, 3})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(
                new int[]{1, 2},
                new int[]{1, 2, 3, 4}
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(
                new int[]{1, 2},
                new int[]{3, 4}
            )
        );
    }

    @Test
    void shouldRejectNullCoefficients() {
        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareCirculant(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(null, new int[]{1})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(new int[]{1}, null)
        );
    }

    @Test
    void shouldRejectInvalidMatrixElements() {
        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareCirculant(new int[]{1, 256})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(
                new int[]{1, -1},
                new int[]{1, 2}
            )
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> multiplier.prepareToeplitz(
                new int[]{1, 2},
                new int[]{1, 256}
            )
        );
    }

    @Test
    void shouldRejectInvalidVectors() {
        PreparedMatrix matrix = multiplier.prepareCirculant(
            new int[]{1, 2}
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> matrix.multiply(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> matrix.multiply(new int[]{1})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> matrix.multiply(new int[]{-1, 2})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> matrix.multiply(new int[]{1, 256})
        );
    }

    @Test
    void shouldDefensivelyCopyToeplitzCoefficients() {
        int[] firstColumn = {1, 2};
        int[] firstRow = {1, 3};

        PreparedMatrix matrix = multiplier.prepareToeplitz(
            firstColumn,
            firstRow
        );

        assertArrayEquals(new int[]{1, 2}, firstColumn);
        assertArrayEquals(new int[]{1, 3}, firstRow);

        firstColumn[1] = 99;
        firstRow[1] = 99;

        assertArrayEquals(
            new int[]{0x0B, 0x0D},
            matrix.multiply(new int[]{4, 5})
        );
    }

    @Test
    void shouldReusePreparedCirculantMatrixSafely() {
        int[] coefficients = {1, 2};
        int[] vector = {4, 5};

        PreparedMatrix matrix = multiplier.prepareCirculant(
            coefficients
        );

        assertArrayEquals(new int[]{1, 2}, coefficients);

        coefficients[1] = 99;

        int[] result1 = matrix.multiply(vector);
        int[] result2 = matrix.multiply(vector);

        assertArrayEquals(new int[]{0x0E, 0x0D}, result1);
        assertArrayEquals(result1, result2);

        assertArrayEquals(new int[]{4, 5}, vector);

        assertNotSame(result1, result2);
        assertNotSame(vector, result1);

        result1[0] = 99;

        assertArrayEquals(
            new int[]{0x0E, 0x0D},
            matrix.multiply(vector)
        );

        assertArrayEquals(
            new int[]{1, 2},
            matrix.multiply(new int[]{1, 0})
        );
    }
}