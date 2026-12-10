package io.github.bagpiper1458.cryptoflow.dto;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Represents the current application status.
 */
@Schema(
    description = "Application availability and status information."
)
public record StatusResponse(

    @Schema(
        description = "Application name.",
        example = "CryptoFlow"
    )
    String application,

    @Schema(
        description = "Current application status.",
        example = "UP"
    )
    String status

) {
}