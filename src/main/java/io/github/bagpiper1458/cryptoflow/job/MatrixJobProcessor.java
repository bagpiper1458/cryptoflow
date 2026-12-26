package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.PreparedMatrix;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

final class MatrixJobProcessor {

    private static final long LIMIT = Duration.ofSeconds(30).toNanos();

    private final MatrixMultiplier naive;
    private final MatrixMultiplier dynamic;
    private final LongSupplier ticks;

    MatrixJobProcessor(LongSupplier ticks) {
        this(new NaiveMatrixMultiplier(), new DynamicMatrixMultiplier(), ticks);
    }

    MatrixJobProcessor(MatrixMultiplier naive, MatrixMultiplier dynamic, LongSupplier ticks) {
        this.naive = naive;
        this.dynamic = dynamic;
        this.ticks = ticks;
    }

    MatrixJobResult verify(MatrixJobCommand command, long started)
            throws InterruptedException, TimeoutException {
        checkpoint(started);
        int size = command.dimension();
        // Reproducible research fixtures only. No application cryptography uses this generator.
        Random random = new Random(42L + size);
        int[] column = coefficients(command, random);
        int[] row = null;
        if (command.matrixType() == MatrixType.TOEPLITZ) {
            row = coefficients(command, random);
            row[0] = column[0];
        }

        checkpoint(started);
        PreparedMatrix first = prepare(naive, column, row);
        checkpoint(started);
        PreparedMatrix second = prepare(dynamic, column, row);
        checkpoint(started);
        boolean matched = true;
        for (int i = 0; i < command.vectorCount(); i++) {
            int[] vector = randomVector(random, size);
            int[] left = first.multiply(vector);
            checkpoint(started);
            int[] right = second.multiply(vector);
            matched &= Arrays.equals(left, right);
            checkpoint(started);
        }
        return new MatrixJobResult(command.matrixType(), size, command.vectorCount(), matched);
    }

    private void checkpoint(long started) throws InterruptedException, TimeoutException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException();
        }
        if (ticks.getAsLong() - started >= LIMIT) {
            throw new TimeoutException();
        }
    }

    private static PreparedMatrix prepare(MatrixMultiplier strategy, int[] column, int[] row) {
        return row == null ? strategy.prepareCirculant(column) : strategy.prepareToeplitz(column, row);
    }

    private static int[] coefficients(MatrixJobCommand command, Random random) {
        if (command.fixture() == Fixture.STANDARD_1) {
            return randomVector(random, command.dimension());
        }
        int[] identity = new int[command.dimension()];
        identity[0] = 1;
        return identity;
    }

    private static int[] randomVector(Random random, int size) {
        int[] values = new int[size];
        for (int i = 0; i < size; i++) {
            values[i] = random.nextInt(256);
        }
        return values;
    }
}
