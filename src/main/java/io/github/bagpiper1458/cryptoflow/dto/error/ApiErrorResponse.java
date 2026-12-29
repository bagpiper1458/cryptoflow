package io.github.bagpiper1458.cryptoflow.dto.error;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Standard error response for CryptoFlow REST APIs.
 */
@Schema(
    description = """
        Standard error response for API failures.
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
            "REQUEST_TOO_LARGE",
            "UNSUPPORTED_REQUEST_MEDIA_TYPE",
            "DECRYPTION_FAILED",
            "CRYPTO_OPERATION_FAILED",
            "USERNAME_ALREADY_EXISTS",
            "INVALID_CREDENTIALS",
            "AUTH_OPERATION_FAILED",
            "AUTH_SERVICE_UNAVAILABLE",
            "UNAUTHORIZED",
            "FORBIDDEN",
            "INVALID_AUTHENTICATION_REQUEST",
            "JOB_NOT_FOUND",
            "JOB_NOT_CANCELLABLE",
            "JOB_REQUEST_TOO_LARGE",
            "JOB_UNSUPPORTED_MEDIA_TYPE",
            "JOB_RATE_LIMIT_EXCEEDED",
            "JOB_ACTIVE_LIMIT_EXCEEDED",
            "JOB_RETAINED_LIMIT_EXCEEDED",
            "JOB_SERVICE_UNAVAILABLE",
            "JOB_OPERATION_FAILED"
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
