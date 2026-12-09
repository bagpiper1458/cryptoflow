package io.github.bagpiper1458.cryptoflow.dto.crypto;

/**
 * Response containing the Base64-encoded AES-GCM payload.
 */
public record EncryptResponse(
    String payloadBase64
) {

    @Override
    public String toString() {
        return "EncryptResponse[REDACTED]";
    }
}