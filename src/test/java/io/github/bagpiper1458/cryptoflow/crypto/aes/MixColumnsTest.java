package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MixColumnsTest {

    static Stream<Arguments> multipliers() {
        return Stream.of(
            Arguments.of("Naive", new NaiveMatrixMultiplier()),
            Arguments.of("Dynamic", new DynamicMatrixMultiplier())
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldMixColumn(
        String name,
        MatrixMultiplier multiplier
    ) {
        MixColumns mixColumns = new MixColumns(multiplier);

        assertArrayEquals(
            new int[]{0x8E, 0x4D, 0xA1, 0xBC},
            mixColumns.mixColumn(
                new int[]{0xDB, 0x13, 0x53, 0x45}
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldInverseMixColumn(
        String name,
        MatrixMultiplier multiplier
    ) {
        MixColumns mixColumns = new MixColumns(multiplier);

        assertArrayEquals(
            new int[]{0xDB, 0x13, 0x53, 0x45},
            mixColumns.inverseMixColumn(
                new int[]{0x8E, 0x4D, 0xA1, 0xBC}
            )
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldRestoreOriginalColumnWithoutMutation(
        String name,
        MatrixMultiplier multiplier
    ) {
        MixColumns mixColumns = new MixColumns(multiplier);

        int[] original = {0x00, 0x57, 0x83, 0xFF};
        int[] snapshot = original.clone();

        int[] mixed = mixColumns.mixColumn(original);
        int[] restored = mixColumns.inverseMixColumn(mixed);

        assertArrayEquals(snapshot, restored);
        assertArrayEquals(snapshot, original);
        assertNotSame(original, mixed);
        assertNotSame(mixed, restored);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldRejectInvalidColumns(
        String name,
        MatrixMultiplier multiplier
    ) {
        MixColumns mixColumns = new MixColumns(multiplier);

        assertThrows(
            IllegalArgumentException.class,
            () -> mixColumns.mixColumn(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> mixColumns.mixColumn(new int[]{1, 2})
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> mixColumns.inverseMixColumn(
                new int[]{0, 1, 2, 256}
            )
        );
    }

    @Test
    void shouldRejectNullMultiplier() {
        assertThrows(
            NullPointerException.class,
            () -> new MixColumns(null)
        );
    }
}