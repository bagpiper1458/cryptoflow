package io.github.bagpiper1458.cryptoflow.dto.error;

/**
 * Standard error response for cryptographic REST APIs.
 */
public record ApiErrorResponse(
    String code,
    String message
) {
}