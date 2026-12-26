package io.github.bagpiper1458.cryptoflow.dto.job;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(requiredProperties = {"jobId", "jobType"})
public record JobSubmissionResponse(
    UUID jobId,
    @Schema(allowableValues = "MATRIX_VERIFICATION") String jobType
) {
    public static final String TYPE = "MATRIX_VERIFICATION";
}
