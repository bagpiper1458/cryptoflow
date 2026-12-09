package io.github.bagpiper1458.cryptoflow.dto;

/**
 * Response containing the application name and status.
 */
public record StatusResponse(
    String application,
    String status
) {
}