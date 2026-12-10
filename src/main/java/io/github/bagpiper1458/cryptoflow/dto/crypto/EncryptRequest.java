package io.github.bagpiper1458.cryptoflow.dto.crypto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

import io.github.bagpiper1458.cryptoflow.validation.CryptoApiLimits;

/**
 * Request for AES-128-GCM authenticated encryption.
 */
@Schema(
    description = "Request for AES-128-GCM authenticated encryption."
)
public record EncryptRequest(

    @NotNull
    @Size(max = CryptoApiLimits.MAX_KEY_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded AES-128 key.
            The decoded key must contain exactly 16 bytes.
            The example key is for testing purposes only.
            """,
        contentEncoding = "base64",
        example = "AAECAwQFBgcICQoLDA0ODw=="
    )
    String keyBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_PLAINTEXT_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded plaintext.
            Supports arbitrary binary data from 0 to 65,536 bytes.
            An empty string represents empty plaintext.
            """,
        contentEncoding = "base64",
        example = "SGVsbG8sIENyeXB0b0Zsb3ch"
    )
    String plaintextBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_AAD_BASE64_LENGTH)
    @Schema(
        description = """
            Base64-encoded additional authenticated data (AAD).
            The decoded length must be between 0 and 4,096 bytes.
            AAD is authenticated but not encrypted.
            An empty string represents empty AAD.
            """,
        contentEncoding = "base64",
        example = "Y3J5cHRvZmxvdy10ZXN0"
    )
    String aadBase64

) {

    @Override
    public String toString() {
        return "EncryptRequest[REDACTED]";
    }
}