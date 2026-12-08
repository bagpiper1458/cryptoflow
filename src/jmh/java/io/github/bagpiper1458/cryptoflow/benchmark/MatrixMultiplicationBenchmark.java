package io.github.bagpiper1458.cryptoflow.benchmark;

import java.util.Random;
import java.util.concurrent.TimeUnit;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.PreparedMatrix;

/**
 * Benchmarks structured matrix multiplication over GF(2^8).
 *
 * Measures preparation, repeated evaluation, and single-use
 * end-to-end execution costs.
 *
 * Repeated evaluation reuses a fixed circulant matrix
 * and cycles through a pool of pre-generated input vectors.
 * This allows the one-time preparation cost to be amortized
 * across multiple matrix-vector multiplications.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
@State(Scope.Thread)
public class MatrixMultiplicationBenchmark {

    private static final int VECTOR_COUNT = 256;
    private static final long RANDOM_SEED = 42L;

    @Param({"NAIVE", "DYNAMIC"})
    public String strategy;

    @Param({"4", "16", "64", "256", "512"})
    public int size;

    private MatrixMultiplier multiplier;
    private PreparedMatrix preparedMatrix;

    private int[] firstColumn;
    private int[][] vectors;
    private int vectorIndex;

    /**
     * Initializes benchmark data and performs one-time
     * matrix preparation outside the measured operations.
     */
    @Setup(Level.Trial)
    public void setup() {

        multiplier = switch (strategy) {
            case "NAIVE" -> new NaiveMatrixMultiplier();
            case "DYNAMIC" -> new DynamicMatrixMultiplier();
            default -> throw new IllegalArgumentException(
                "Unknown strategy: " + strategy
            );
        };

        Random random = new Random(RANDOM_SEED + size);

        firstColumn = new int[size];
        vectors = new int[VECTOR_COUNT][size];

        // Generate a fixed circulant matrix.
        for (int i = 0; i < size; i++) {
            firstColumn[i] = random.nextInt(256);
        }

        // Pre-generate input vectors to exclude random
        // number generation from benchmark measurements.
        for (int v = 0; v < VECTOR_COUNT; v++) {
            for (int i = 0; i < size; i++) {
                vectors[v][i] = random.nextInt(256);
            }
        }

        vectorIndex = 0;

        // Perform one-time preparation for repeated evaluation.
        preparedMatrix =
            multiplier.prepareCirculant(firstColumn);
    }

    /**
     * Returns the next pre-generated input vector.
     */
    private int[] nextVector() {
        int[] vector = vectors[vectorIndex];

        vectorIndex = (vectorIndex + 1) % VECTOR_COUNT;

        return vector;
    }

    /**
     * Measures matrix preparation cost only.
     */
    @Benchmark
    public PreparedMatrix preparation() {
        return multiplier.prepareCirculant(firstColumn);
    }

    /**
     * Measures repeated matrix-vector multiplication
     * using a fixed, previously prepared circulant matrix.
     *
     * Matrix preparation is excluded from the measurement.
     */
    @Benchmark
    public int[] evaluation() {
        return preparedMatrix.multiply(nextVector());
    }

    /**
     * Measures the total cost of matrix preparation
     * followed by a single matrix-vector multiplication.
     *
     * Represents a workload without preparation reuse.
     */
    @Benchmark
    public int[] endToEnd() {
        PreparedMatrix matrix =
            multiplier.prepareCirculant(firstColumn);

        return matrix.multiply(nextVector());
    }
}