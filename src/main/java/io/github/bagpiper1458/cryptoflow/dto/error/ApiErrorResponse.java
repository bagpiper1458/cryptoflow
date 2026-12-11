package io.github.bagpiper1458.cryptoflow.dto.error;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Standard error response for cryptographic REST APIs.
 */
@Schema(
    description = """
        Standard error response for cryptographic API failures.
        Does not expose sensitive input values or internal
        exception details.
        """
)
public record ApiErrorResponse(

    @Schema(
        description = "Machine-readable error code.",
        allowableValues = {
            "INVALID_CRYPTO_INPUT",
            "VALIDATION_FAILED",
            "MALFORMED_REQUEST",
            "DECRYPTION_FAILED",
            "CRYPTO_OPERATION_FAILED",
            "USERNAME_ALREADY_EXISTS",
            "INVALID_CREDENTIALS",
            "AUTH_OPERATION_FAILED",
            "UNAUTHORIZED",
            "FORBIDDEN",
            "INVALID_AUTHENTICATION_REQUEST"
        }
    )
    String code,

    @Schema(
        description = """
            Human-readable error message.
            The message does not include cryptographic keys,
            plaintext, or internal exception details.
            """
    )
    String message

) {
}