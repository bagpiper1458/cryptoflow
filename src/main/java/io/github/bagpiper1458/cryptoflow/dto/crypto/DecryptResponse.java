package io.github.bagpiper1458.cryptoflow.dto.crypto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Response containing authenticated and decrypted plaintext.
 */
@Schema(
    description = "Result of successful authenticated decryption."
)
public record DecryptResponse(

    @Schema(
        description = """
            Base64-encoded plaintext returned after successful
            authentication tag verification.

            The decoded plaintext may contain arbitrary binary data
            from 0 to 65,536 bytes.

            No plaintext is returned if authentication fails.
            """,
        contentEncoding = "base64",
        example = "SGVsbG8sIENyeXB0b0Zsb3ch"
    )
    String plaintextBase64

) {

    @Override
    public String toString() {
        return "DecryptResponse[REDACTED]";
    }
}