package io.github.bagpiper1458.cryptoflow.dto.crypto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Response containing the AES-GCM encrypted payload.
 */
@Schema(
    description = "Result of authenticated encryption."
)
public record EncryptResponse(

    @Schema(
        description = """
            Base64-encoded AES-GCM payload containing a 12-byte
            nonce, ciphertext, and a 16-byte authentication tag.

            The decoded payload length equals the plaintext
            length plus 28 bytes.

            The example is a fixed test vector.
            Actual encryption results use randomly generated nonces.
            """,
        contentEncoding = "base64",
        example = "AAAAAAAAAAAAAAAAAbPrP/a3hs+R8AocD8fc8s6Mtm62l5uSsYueovywYLyzVQ=="
    )
    String payloadBase64

) {

    @Override
    public String toString() {
        return "EncryptResponse[REDACTED]";
    }
}