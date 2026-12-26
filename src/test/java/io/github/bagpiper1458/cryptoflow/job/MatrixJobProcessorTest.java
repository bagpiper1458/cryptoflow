package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.Random;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.PreparedMatrix;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.*;
import static org.junit.jupiter.api.Assertions.*;

class MatrixJobProcessorTest {

    private static final long LIMIT = Duration.ofSeconds(30).toNanos();
    private static final MatrixJobCommand SMALL = new MatrixJobCommand(CIRCULANT, 64, 3, STANDARD_1);

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1, 32, 65, 1024, Integer.MAX_VALUE})
    void rejectsUnsupportedDimensions(int size) {
        assertThrows(IllegalArgumentException.class, () -> new MatrixJobCommand(TOEPLITZ, size, 1, IDENTITY));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 257, Integer.MAX_VALUE})
    void rejectsUnboundedVectorCounts(int count) {
        assertThrows(IllegalArgumentException.class, () -> new MatrixJobCommand(CIRCULANT, 64, count, STANDARD_1));
    }

    @Test
    void requiresNamedTypeAndFixture() {
        assertThrows(NullPointerException.class, () -> new MatrixJobCommand(null, 64, 1, IDENTITY));
        assertThrows(NullPointerException.class, () -> new MatrixJobCommand(TOEPLITZ, 64, 1, null));
    }

    @ParameterizedTest
    @CsvSource({
        "TOEPLITZ,64", "TOEPLITZ,128", "TOEPLITZ,256", "TOEPLITZ,512",
        "CIRCULANT,64", "CIRCULANT,128", "CIRCULANT,256", "CIRCULANT,512"
    })
    void checksBothStrategiesAgainstIndependentReferenceAndIdentity(MatrixType type, int size)
            throws Exception {
        for (var fixture : MatrixJobCommand.Fixture.values()) {
            var command = new MatrixJobCommand(type, size, 2, fixture);
            var naive = new CheckedStrategy(new NaiveMatrixMultiplier(), command);
            var dynamic = new CheckedStrategy(new DynamicMatrixMultiplier(), command);
            var processor = new MatrixJobProcessor(naive, dynamic, () -> 0);
            assertEquals(new MatrixJobResult(type, size, 2, true), processor.verify(command, 0));
            for (var strategy : new CheckedStrategy[] {naive, dynamic}) {
                assertEquals(1, strategy.preparations);
                assertEquals(2, strategy.evaluations);
            }
        }
    }

    @Test
    void completesMaximumWorkloadWithoutASpeedThreshold() throws Exception {
        var command = new MatrixJobCommand(TOEPLITZ, 512, 256, STANDARD_1);
        assertEquals(new MatrixJobResult(TOEPLITZ, 512, 256, true),
            new MatrixJobProcessor(() -> 0).verify(command, 0));
    }

    @Test
    void firstMismatchStillVerifiesEveryVector() throws Exception {
        var naive = new CheckedStrategy(new NaiveMatrixMultiplier(), SMALL);
        var dynamic = new CheckedStrategy(new DynamicMatrixMultiplier(), SMALL);
        dynamic.changeFirstOutput = true;
        var processor = new MatrixJobProcessor(naive, dynamic, () -> 0);
        assertEquals(new MatrixJobResult(CIRCULANT, 64, 3, false), processor.verify(SMALL, 0));
        assertEquals(3, naive.evaluations);
        assertEquals(3, dynamic.evaluations);
    }

    @Test
    void checksBeforeAndBetweenPreparationsAndEvaluations() throws Exception {
        AtomicLong tick = new AtomicLong(LIMIT);
        var naive = new CheckedStrategy(new NaiveMatrixMultiplier(), SMALL);
        var dynamic = new CheckedStrategy(new DynamicMatrixMultiplier(), SMALL);
        var processor = new MatrixJobProcessor(naive, dynamic, tick::get);
        assertThrows(TimeoutException.class, () -> processor.verify(SMALL, 0));
        assertEquals(0, naive.preparations);
        tick.set(LIMIT - 1);
        naive.afterPreparation = tick::incrementAndGet;
        assertThrows(TimeoutException.class, () -> processor.verify(SMALL, 0));
        assertEquals(1, naive.preparations);
        assertEquals(0, dynamic.preparations);

        var first = new CheckedStrategy(new NaiveMatrixMultiplier(), SMALL);
        first.afterEvaluation = tick::incrementAndGet;
        tick.set(LIMIT - 1);
        var secondRun = new MatrixJobProcessor(first, dynamic, tick::get);
        assertThrows(TimeoutException.class, () -> secondRun.verify(SMALL, 0));
        assertEquals(1, first.evaluations);
        assertEquals(0, dynamic.evaluations);
        assertTrue(new MatrixJobProcessor(() -> LIMIT - 1).verify(SMALL, 0).allMatched());
    }

    @Test
    void checksInterruptAfterMultiplicationAndPreservesFlag() {
        var first = new CheckedStrategy(new NaiveMatrixMultiplier(), SMALL);
        first.afterEvaluation = Thread.currentThread()::interrupt;
        var second = new CheckedStrategy(new DynamicMatrixMultiplier(), SMALL);
        var processor = new MatrixJobProcessor(first, second, () -> 0);
        try {
            assertThrows(InterruptedException.class, () -> processor.verify(SMALL, 0));
            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals(0, second.evaluations);
        } finally {
            Thread.interrupted();
        }
    }

    private static final class CheckedStrategy implements MatrixMultiplier {
        private final MatrixMultiplier delegate;
        private final MatrixJobCommand command;
        private final Random expected;
        private int preparations;
        private int evaluations;
        private boolean changeFirstOutput;
        private Runnable afterPreparation = () -> {};
        private Runnable afterEvaluation = () -> {};

        CheckedStrategy(MatrixMultiplier delegate, MatrixJobCommand command) {
            this.delegate = delegate;
            this.command = command;
            expected = new Random(42L + command.dimension());
        }

        @Override
        public PreparedMatrix prepareCirculant(int[] column) {
            assertEquals(CIRCULANT, command.matrixType());
            return checked(delegate.prepareCirculant(column), column, null);
        }

        @Override
        public PreparedMatrix prepareToeplitz(int[] column, int[] row) {
            assertEquals(TOEPLITZ, command.matrixType());
            return checked(delegate.prepareToeplitz(column, row), column, row);
        }

        private int[] nextVector() {
            return IntStream.generate(() -> expected.nextInt(256)).limit(command.dimension()).toArray();
        }

        private PreparedMatrix checked(PreparedMatrix prepared, int[] column, int[] row) {
            preparations++;
            if (command.fixture() == STANDARD_1) {
                assertArrayEquals(nextVector(), column);
                if (row != null) {
                    int[] expectedRow = nextVector();
                    expectedRow[0] = column[0];
                    assertArrayEquals(expectedRow, row);
                }
            }
            afterPreparation.run();
            return new PreparedMatrix() {
                @Override
                public int size() {
                    return prepared.size();
                }

                @Override
                public int[] multiply(int[] vector) {
                    evaluations++;
                    assertArrayEquals(nextVector(), vector);
                    int[] answer = command.fixture() == IDENTITY
                        ? vector.clone() : reference(column, row, vector);
                    int[] actual = prepared.multiply(vector);
                    assertArrayEquals(answer, actual);
                    if (changeFirstOutput && evaluations == 1) {
                        actual[0] ^= 1;
                    }
                    afterEvaluation.run();
                    return actual;
                }
            };
        }
    }

    // Dense reference using polynomial multiplication and reduction, independent of both strategies.
    private static int[] reference(int[] column, int[] row, int[] vector) {
        int n = vector.length;
        int[] result = new int[n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                int coefficient = row == null ? column[Math.floorMod(i - j, n)]
                    : i >= j ? column[i - j] : row[j - i];
                int product = 0;
                for (int bit = 0; bit < 8; bit++) {
                    if ((vector[j] & (1 << bit)) != 0) {
                        product ^= coefficient << bit;
                    }
                }
                for (int bit = 14; bit >= 8; bit--) {
                    if ((product & (1 << bit)) != 0) {
                        product ^= 0x11B << (bit - 8);
                    }
                }
                result[i] ^= product;
            }
        }
        return result;
    }
}
