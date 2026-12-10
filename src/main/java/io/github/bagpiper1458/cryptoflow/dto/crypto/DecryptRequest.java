package io.github.bagpiper1458.cryptoflow.dto.crypto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

import io.github.bagpiper1458.cryptoflow.validation.CryptoApiLimits;

/**
 * Request for AES-128-GCM authenticated decryption.
 */
@Schema(
    description = "Request for AES-128-GCM authenticated decryption."
)
public record DecryptRequest(

    @NotNull
    @Size(max = CryptoApiLimits.MAX_KEY_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded AES-128 key used during encryption.
            The decoded key must contain exactly 16 bytes.
            An incorrect key causes authentication failure.
            """,
        contentEncoding = "base64",
        example = "AAECAwQFBgcICQoLDA0ODw=="
    )
    String keyBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_PAYLOAD_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded AES-GCM payload containing the nonce,
            ciphertext, and authentication tag.

            The decoded payload length must be between
            28 and 65,564 bytes.

            The example is a valid fixed test vector.
            """,
        contentEncoding = "base64",
        example = "AAAAAAAAAAAAAAAAAbPrP/a3hs+R8AocD8fc8s6Mtm62l5uSsYueovywYLyzVQ=="
    )
    String payloadBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_AAD_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded additional authenticated data (AAD).
            The decoded length must be between 0 and 4,096 bytes.

            The AAD must match the original AAD supplied during
            encryption. An incorrect AAD causes authentication failure.
            """,
        contentEncoding = "base64",
        example = "Y3J5cHRvZmxvdy10ZXN0"
    )
    String aadBase64

) {

    @Override
    public String toString() {
        return "DecryptRequest[REDACTED]";
    }
}