package io.github.bagpiper1458.cryptoflow.validation;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.Function;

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

    @Test
    void acceptsValuesJustInsideTheDecodedBoundaries() {
        assertEquals(65535, CryptoInputDecoder.decodePlaintext(encodeBytes(65535)).length);
        assertEquals(4095, CryptoInputDecoder.decodeAad(encodeBytes(4095)).length);
        assertEquals(29, CryptoInputDecoder.decodePayload(encodeBytes(29)).length);
        assertEquals(65563, CryptoInputDecoder.decodePayload(encodeBytes(65563)).length);
    }

    @Test
    void distinguishesDecodedLimitsWithinTheSamePaddedLength() {
        checkMaximum(CryptoInputDecoder::decodeKey, 16, 24);
        checkMaximum(CryptoInputDecoder::decodePlaintext, 65536, 87384);
        checkMaximum(CryptoInputDecoder::decodeAad, 4096, 5464);
        checkMaximum(CryptoInputDecoder::decodePayload, 65564, 87420);
    }

    private static void checkMaximum(Function<String, byte[]> decode, int maximum, int encodedLimit) {
        byte[] bytes = new byte[maximum];
        String padded = Base64.getEncoder().encodeToString(bytes);
        String unpadded = Base64.getEncoder().withoutPadding().encodeToString(bytes);
        assertEquals(encodedLimit, padded.length());
        assertTrue(unpadded.length() < encodedLimit);
        assertTrue(Arrays.equals(bytes, decode.apply(padded)));
        assertTrue(Arrays.equals(bytes, decode.apply(unpadded)));

        String excess = encodeBytes(maximum + 1);
        assertEquals(encodedLimit, excess.length());
        assertInvalidInput(() -> decode.apply(excess));
        assertInvalidInput(() -> decode.apply(
            Base64.getEncoder().withoutPadding().encodeToString(new byte[maximum + 1])));
    }

    @Test
    void preservesBasicDecoderHandlingOfUnusedBitsAndMalformedInput() {
        // The JDK basic decoder accepts non-zero unused bits in the last sextet.
        String canonical = encodeBytes(16);
        String alternate = canonical.substring(0, canonical.length() - 3) + "B==";
        assertFalse(canonical.equals(alternate));
        assertTrue(Arrays.equals(CryptoInputDecoder.decodeKey(canonical),
            CryptoInputDecoder.decodeKey(alternate)));
        assertInvalidInput(() -> CryptoInputDecoder.decodePlaintext("A"));
        assertInvalidInput(() -> CryptoInputDecoder.decodeAad("AA="));
        assertInvalidInput(() -> CryptoInputDecoder.decodePayload(encodeBytes(28) + "\n"));
    }

    @Test
    void measuresMultibyteDataInDecodedBytes() {
        String text = "\uD83D\uDD10".repeat(1024);
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        assertEquals(4096, data.length);
        assertTrue(Arrays.equals(data, CryptoInputDecoder.decodeAad(
            Base64.getEncoder().encodeToString(data))));
        assertInvalidInput(() -> CryptoInputDecoder.decodeAad(
            Base64.getEncoder().encodeToString((text + "x").getBytes(StandardCharsets.UTF_8))));
    }
}
