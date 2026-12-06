package io.github.bagpiper1458.cryptoflow.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class GaloisFieldTest {

    @Test
    void shouldAddTwoFieldElements() {
        assertEquals(0xD4, GaloisField.add(0x57, 0x83));
    }

    @Test
    void shouldReturnSameElementWhenAddingZero() {
        assertEquals(0x57, GaloisField.add(0x57, 0x00));
    }

    @Test
    void shouldReturnZeroWhenAddingSameElement() {
        assertEquals(0x00, GaloisField.add(0x57, 0x57));
    }

    @Test
    void shouldBeCommutative() {
        assertEquals(
            GaloisField.add(0x57, 0x83),
            GaloisField.add(0x83, 0x57)
        );
    }

    @Test
    void shouldRejectNegativeFirstOperand() {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.add(-1, 0)
        );
    }

    @Test
    void shouldRejectFirstOperandAbove255() {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.add(256, 0)
        );
    }

    @Test
    void shouldRejectNegativeSecondOperand() {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.add(0, -1)
        );
    }

    @Test
    void shouldRejectSecondOperandAbove255() {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.add(0, 256)
        );
    }

    @ParameterizedTest
    @CsvSource({
        "0x00, 0x00",
        "0x01, 0x02",
        "0x57, 0xAE",
        "0x7F, 0xFE",
        "0x80, 0x1B",
        "0xAE, 0x47",
        "0xFF, 0xE5"
    })
    void shouldComputeXtimeCorrectly(int input, int expected) {
        assertEquals(expected, GaloisField.xtime(input));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 256})
    void shouldRejectInvalidXtimeInput(int input) {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.xtime(input)
        );
    }

    @ParameterizedTest
    @CsvSource({
        "0x00, 0x00, 0x00",
        "0x57, 0x00, 0x00",
        "0x00, 0x57, 0x00",
        "0x57, 0x01, 0x57",
        "0x01, 0x57, 0x57",
        "0x57, 0x02, 0xAE",
        "0x57, 0x03, 0xF9",
        "0x57, 0x13, 0xFE",
        "0x13, 0x57, 0xFE",
        "0xFF, 0xFF, 0x13"
    })
    void shouldMultiplyCorrectly(int a, int b, int expected) {
        assertEquals(expected, GaloisField.multiply(a, b));
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 0",
        "256, 0",
        "0, -1",
        "0, 256"
    })
    void shouldRejectInvalidMultiplicationInputs(int a, int b) {
        assertThrows(
            IllegalArgumentException.class,
            () -> GaloisField.multiply(a, b)
        );
    }

    private static int referenceMultiply(int a, int b) {
        int product = 0;

        // Polynomial multiplication over GF(2)
        for (int i = 0; i < 8; i++) {
            if ((b & (1 << i)) != 0) {
                product ^= a << i;
            }
        }

        // Polynomial reduction modulo the AES polynomial
        for (int i = 14; i >= 8; i--) {
            if ((product & (1 << i)) != 0) {
                product ^= 0x11B << (i - 8);
            }
        }

        return product;
    }

    @Test
    void shouldMatchReferenceForAllFieldElements() {
        for (int a = 0; a < 256; a++) {
            for (int b = 0; b < 256; b++) {
                int expected = referenceMultiply(a, b);
                int actual = GaloisField.multiply(a, b);

                assertEquals(
                    expected,
                    actual,
                    "Multiplication failed for a=" + a + ", b=" + b
                );
            }
        }
    }

}