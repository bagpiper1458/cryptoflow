package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.HexFormat;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesStateTest {

    private static final String PLAINTEXT =
        "00112233445566778899aabbccddeeff";

    private static final String ROUND_KEY =
        "000102030405060708090a0b0c0d0e0f";

    private static final String AFTER_ADD_ROUND_KEY =
        "00102030405060708090a0b0c0d0e0f0";

    private static final String AFTER_SUB_BYTES =
        "63cab7040953d051cd60e0e7ba70e18c";

    private static final String AFTER_SHIFT_ROWS =
        "6353e08c0960e104cd70b751bacad0e7";

    private static final String AFTER_MIX_COLUMNS =
        "5f72641557f5bc92f7be3b291db9f91a";

    static Stream<Arguments> multipliers() {
        return Stream.of(
            Arguments.of("Naive", new NaiveMatrixMultiplier()),
            Arguments.of("Dynamic", new DynamicMatrixMultiplier())
        );
    }

    @Test
    void shouldPreserveInputAndOutputIndependence() {
        byte[] input = hex(PLAINTEXT);

        AesState state = new AesState(input);

        input[0] = 99;

        assertArrayEquals(
            hex(PLAINTEXT),
            state.toByteArray()
        );

        byte[] output = state.toByteArray();
        output[0] = 99;

        assertArrayEquals(
            hex(PLAINTEXT),
            state.toByteArray()
        );
    }

    @Test
    void shouldRejectInvalidBlocks() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new AesState(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesState(new byte[15])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesState(new byte[17])
        );
    }

    @Test
    void shouldApplySubBytes() {
        AesState state =
            new AesState(hex(AFTER_ADD_ROUND_KEY));

        state.subBytes();

        assertArrayEquals(
            hex(AFTER_SUB_BYTES),
            state.toByteArray()
        );
    }

    @Test
    void shouldApplyInverseSubBytes() {
        AesState state =
            new AesState(hex(AFTER_SUB_BYTES));

        state.inverseSubBytes();

        assertArrayEquals(
            hex(AFTER_ADD_ROUND_KEY),
            state.toByteArray()
        );
    }

    @Test
    void shouldApplyShiftRows() {
        AesState state =
            new AesState(hex(AFTER_SUB_BYTES));

        state.shiftRows();

        assertArrayEquals(
            hex(AFTER_SHIFT_ROWS),
            state.toByteArray()
        );
    }

    @Test
    void shouldApplyInverseShiftRows() {
        AesState state =
            new AesState(hex(AFTER_SHIFT_ROWS));

        state.inverseShiftRows();

        assertArrayEquals(
            hex(AFTER_SUB_BYTES),
            state.toByteArray()
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldApplyMixColumns(
        String name,
        MatrixMultiplier multiplier
    ) {
        AesState state =
            new AesState(hex(AFTER_SHIFT_ROWS));

        state.mixColumns(new MixColumns(multiplier));

        assertArrayEquals(
            hex(AFTER_MIX_COLUMNS),
            state.toByteArray()
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldApplyInverseMixColumns(
        String name,
        MatrixMultiplier multiplier
    ) {
        AesState state =
            new AesState(hex(AFTER_MIX_COLUMNS));

        state.inverseMixColumns(
            new MixColumns(multiplier)
        );

        assertArrayEquals(
            hex(AFTER_SHIFT_ROWS),
            state.toByteArray()
        );
    }

    @Test
    void shouldApplyAddRoundKey() {
        byte[] roundKey = hex(ROUND_KEY);

        AesState state =
            new AesState(hex(PLAINTEXT));

        state.addRoundKey(roundKey);

        assertArrayEquals(
            hex(AFTER_ADD_ROUND_KEY),
            state.toByteArray()
        );

        assertArrayEquals(hex(ROUND_KEY), roundKey);

        state.addRoundKey(roundKey);

        assertArrayEquals(
            hex(PLAINTEXT),
            state.toByteArray()
        );
    }

    @Test
    void shouldRejectInvalidRoundKeys() {
        AesState state = new AesState(new byte[16]);

        assertThrows(
            IllegalArgumentException.class,
            () -> state.addRoundKey(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> state.addRoundKey(new byte[15])
        );
    }

    @Test
    void shouldInvertAllSBoxValues() {
        for (int value = 0; value < 256; value++) {
            assertEquals(
                value,
                AesSBox.inverseSubstitute(
                    AesSBox.substitute(value)
                )
            );

            assertEquals(
                value,
                AesSBox.substitute(
                    AesSBox.inverseSubstitute(value)
                )
            );
        }
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}