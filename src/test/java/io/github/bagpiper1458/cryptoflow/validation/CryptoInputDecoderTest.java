package io.github.bagpiper1458.cryptoflow.validation;

import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import io.github.bagpiper1458.cryptoflow.exception.InvalidCryptoInputException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests Base64 decoding and cryptographic API input boundaries.
 */
class CryptoInputDecoderTest {

    private static String encodeBytes(int length) {
        return Base64.getEncoder()
            .encodeToString(new byte[length]);
    }

    private static void assertInvalidInput(Executable executable) {
        assertThrows(
            InvalidCryptoInputException.class,
            executable
        );
    }

    @Test
    void shouldDecodeValidKey() {
        byte[] key = CryptoInputDecoder.decodeKey(
            encodeBytes(16)
        );

        assertArrayEquals(new byte[16], key);
    }

    @Test
    void shouldRejectInvalidKeyLengths() {
        for (int length : new int[]{0, 15, 17}) {
            assertInvalidInput(
                () -> CryptoInputDecoder.decodeKey(
                    encodeBytes(length)
                )
            );
        }
    }

    @Test
    void shouldRejectInvalidBase64() {
        assertInvalidInput(
            () -> CryptoInputDecoder.decodeKey("%%%")
        );
    }

    @Test
    void shouldRejectNullInputs() {
        assertInvalidInput(
            () -> CryptoInputDecoder.decodeKey(null)
        );

        assertInvalidInput(
            () -> CryptoInputDecoder.decodePlaintext(null)
        );

        assertInvalidInput(
            () -> CryptoInputDecoder.decodePayload(null)
        );

        assertInvalidInput(
            () -> CryptoInputDecoder.decodeAad(null)
        );
    }

    @Test
    void shouldAcceptPlaintextBoundaries() {
        assertEquals(
            0,
            CryptoInputDecoder.decodePlaintext("").length
        );

        assertEquals(
            65536,
            CryptoInputDecoder.decodePlaintext(
                encodeBytes(65536)
            ).length
        );
    }

    @Test
    void shouldRejectOversizedPlaintext() {
        String oversized = encodeBytes(65537);

        // The encoded length still satisfies the DTO size limit.
        assertEquals(
            CryptoApiLimits.MAX_PLAINTEXT_BASE64_LENGTH,
            oversized.length()
        );

        // The decoded length must nevertheless be rejected.
        assertInvalidInput(
            () -> CryptoInputDecoder.decodePlaintext(oversized)
        );
    }

    @Test
    void shouldAcceptPayloadBoundaries() {
        assertEquals(
            28,
            CryptoInputDecoder.decodePayload(
                encodeBytes(28)
            ).length
        );

        assertEquals(
            65564,
            CryptoInputDecoder.decodePayload(
                encodeBytes(65564)
            ).length
        );
    }

    @Test
    void shouldRejectInvalidPayloadLengths() {
        for (int length : new int[]{27, 65565}) {
            assertInvalidInput(
                () -> CryptoInputDecoder.decodePayload(
                    encodeBytes(length)
                )
            );
        }
    }

    @Test
    void shouldAcceptAadBoundaries() {
        assertEquals(
            0,
            CryptoInputDecoder.decodeAad("").length
        );

        assertEquals(
            4096,
            CryptoInputDecoder.decodeAad(
                encodeBytes(4096)
            ).length
        );
    }

    @Test
    void shouldRejectOversizedAad() {
        assertInvalidInput(
            () -> CryptoInputDecoder.decodeAad(
                encodeBytes(4097)
            )
        );
    }

    @Test
    void shouldAcceptUnpaddedBase64() {
        String unpadded = Base64.getEncoder()
            .withoutPadding()
            .encodeToString(new byte[16]);

        assertArrayEquals(
            new byte[16],
            CryptoInputDecoder.decodeKey(unpadded)
        );
    }

    @Test
    void shouldCalculateCorrectEncodedLengthLimits() {
        assertEquals(
            24,
            CryptoApiLimits.MAX_KEY_BASE64_LENGTH
        );

        assertEquals(
            87384,
            CryptoApiLimits.MAX_PLAINTEXT_BASE64_LENGTH
        );

        assertEquals(
            5464,
            CryptoApiLimits.MAX_AAD_BASE64_LENGTH
        );

        assertEquals(
            87420,
            CryptoApiLimits.MAX_PAYLOAD_BASE64_LENGTH
        );
    }
}