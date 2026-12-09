package io.github.bagpiper1458.cryptoflow.dto.crypto;

/**
 * Response containing the authenticated plaintext.
 */
public record DecryptResponse(
    String plaintextBase64
) {

    @Override
    public String toString() {
        return "DecryptResponse[REDACTED]";
    }
}