package io.github.bagpiper1458.cryptoflow.validation;

import java.util.Base64;

import io.github.bagpiper1458.cryptoflow.exception.InvalidCryptoInputException;

/**
 * Decodes and validates Base64-encoded cryptographic API inputs.
 */
public final class CryptoInputDecoder {

    private CryptoInputDecoder() {
    }

    public static byte[] decodeKey(String value) {
        return decode(
            value,
            "keyBase64",
            CryptoApiLimits.KEY_SIZE,
            CryptoApiLimits.KEY_SIZE
        );
    }

    public static byte[] decodePlaintext(String value) {
        return decode(
            value,
            "plaintextBase64",
            0,
            CryptoApiLimits.MAX_PLAINTEXT_SIZE
        );
    }

    public static byte[] decodePayload(String value) {
        return decode(
            value,
            "payloadBase64",
            CryptoApiLimits.PAYLOAD_OVERHEAD,
            CryptoApiLimits.MAX_PAYLOAD_SIZE
        );
    }

    public static byte[] decodeAad(String value) {
        return decode(
            value,
            "aadBase64",
            0,
            CryptoApiLimits.MAX_AAD_SIZE
        );
    }

    private static byte[] decode(
        String value,
        String fieldName,
        int minLength,
        int maxLength
    ) {

        if (value == null) {
            throw new InvalidCryptoInputException(
                fieldName + " must not be null"
            );
        }

        byte[] decoded;

        try {
            decoded = Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            throw new InvalidCryptoInputException(
                fieldName + " must contain valid Base64"
            );
        }

        if (decoded.length < minLength
            || decoded.length > maxLength) {

            throw new InvalidCryptoInputException(
                fieldName + " has an invalid decoded length"
            );
        }

        return decoded;
    }
}