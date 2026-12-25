package io.github.bagpiper1458.cryptoflow.crypto.matrix;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.junit.jupiter.api.Assertions.*;

class MatrixMultiplierConcurrencyTest {

    private static final int WORKERS = 8;

    static Stream<Arguments> matrices() {
        Stream.Builder<Arguments> cases = Stream.builder();
        for (int size : new int[]{1, 4, 16, 64}) {
            cases.add(Arguments.of("Naive Toeplitz", size,
                new NaiveMatrixMultiplier(), false));
            cases.add(Arguments.of("Naive Circulant", size,
                new NaiveMatrixMultiplier(), true));
            cases.add(Arguments.of("Dynamic Toeplitz", size,
                new DynamicMatrixMultiplier(), false));
            cases.add(Arguments.of("Dynamic Circulant", size,
                new DynamicMatrixMultiplier(), true));
        }
        return cases.build();
    }

    @ParameterizedTest(name = "{0}, size={1}")
    @MethodSource("matrices")
    void shouldPrepareDifferentMatricesConcurrently(
            String name, int size, MatrixMultiplier multiplier, boolean circulant)
            throws InterruptedException {
        runConcurrently(worker -> {
            int[] column = values(size, 1 + worker);
            int[] row = values(size, 20 + worker);
            row[0] = column[0];
            int[] vector = values(size, 40 + worker);
            int[] originalColumn = column.clone();
            int[] originalRow = row.clone();
            int[] expected = referenceMultiply(column, row, circulant, vector);

            PreparedMatrix matrix = circulant
                ? multiplier.prepareCirculant(column)
                : multiplier.prepareToeplitz(column, row);

            assertEquals(size, matrix.size());
            assertArrayEquals(originalColumn, column);
            assertArrayEquals(originalRow, row);
            assertArrayEquals(expected, matrix.multiply(vector));
        });
    }

    @ParameterizedTest(name = "{0}, size={1}")
    @MethodSource("matrices")
    void shouldReusePreparedMatrixWithIndependentResults(
            String name, int size, MatrixMultiplier multiplier, boolean circulant)
            throws InterruptedException {
        int[] column = values(size, 51);
        int[] row = values(size, 52);
        row[0] = column[0];
        int[] shared = values(size, 53);
        int[] snapshot = shared.clone();
        int[] expected = referenceMultiply(column, row, circulant, shared);
        int[][] vectors = new int[WORKERS][];
        int[][] products = new int[WORKERS][];
        int[][] outputs = new int[WORKERS][];
        for (int i = 0; i < WORKERS; i++) {
            vectors[i] = values(size, 60 + i);
            products[i] = referenceMultiply(column, row, circulant, vectors[i]);
        }

        PreparedMatrix matrix = circulant
            ? multiplier.prepareCirculant(column)
            : multiplier.prepareToeplitz(column, row);

        // Invalidate the original coefficients only after preparation, before sharing.
        Arrays.fill(column, 0);
        Arrays.fill(row, 0);

        runConcurrently(worker -> {
            for (int i = 0; i < 8; i++) {
                assertArrayEquals(products[worker], matrix.multiply(vectors[worker]));
                assertArrayEquals(expected, matrix.multiply(shared));
            }
            outputs[worker] = matrix.multiply(shared);
        });

        assertArrayEquals(snapshot, shared);
        for (int i = 0; i < WORKERS; i++) {
            assertNotSame(shared, outputs[i]);
            assertArrayEquals(expected, outputs[i]);
            for (int j = 0; j < i; j++) {
                assertNotSame(outputs[j], outputs[i]);
            }
        }
        outputs[0][0] ^= 1;
        for (int i = 1; i < WORKERS; i++) {
            assertArrayEquals(expected, outputs[i]);
        }
        assertArrayEquals(expected, matrix.multiply(shared));
    }

    private static int[] values(int size, int seed) {
        int[] values = new Random(seed).ints(size, 0, 256).toArray();
        values[0] = seed; // Keep worker inputs distinct even for size one.
        return values;
    }

    private static int[] referenceMultiply(
            int[] column, int[] row, boolean circulant, int[] vector) {
        int n = vector.length;
        int[] result = new int[n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int coefficient;
                if (circulant) {
                    coefficient = column[Math.floorMod(i - j, n)];
                } else {
                    coefficient = i >= j ? column[i - j] : row[j - i];
                }
                result[i] ^= referenceProduct(coefficient, vector[j]);
            }
        }
        return result;
    }

    // Use the polynomial reference from GaloisFieldTest, independent of both strategies.
    private static int referenceProduct(int a, int b) {
        int product = 0;
        for (int i = 0; i < 8; i++) {
            if ((b & (1 << i)) != 0) {
                product ^= a << i;
            }
        }
        for (int i = 14; i >= 8; i--) {
            if ((product & (1 << i)) != 0) {
                product ^= 0x11B << (i - 8);
            }
        }
        return product;
    }

    private static void runConcurrently(IntConsumer operation)
            throws InterruptedException {
        CyclicBarrier start = new CyclicBarrier(WORKERS);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < WORKERS; i++) {
            int worker = i;
            tasks.add(() -> {
                start.await(10, TimeUnit.SECONDS);
                operation.accept(worker);
                return null;
            });
        }

        ExecutorService pool = Executors.newFixedThreadPool(WORKERS);
        try {
            List<Future<Void>> results = pool.invokeAll(tasks, 20, TimeUnit.SECONDS);
            // Timed invokeAll returns only completed or cancelled futures.
            assertAll(results.stream().map(result -> () -> result.get()));
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }
}
