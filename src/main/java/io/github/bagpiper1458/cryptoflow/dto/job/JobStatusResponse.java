package io.github.bagpiper1458.cryptoflow.dto.job;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import io.github.bagpiper1458.cryptoflow.job.JobSnapshot;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(requiredProperties = {"jobId", "jobType", "status", "submittedAt"})
public record JobStatusResponse(
    UUID jobId,
    @Schema(allowableValues = "MATRIX_VERIFICATION") String jobType,
    JobStatus status,
    Instant submittedAt,
    @Schema(description = "Absent if the job never started.") Instant startedAt,
    @Schema(description = "Present for terminal states.") Instant completedAt,
    @Schema(description = "Terminal outcome time plus five minutes.") Instant expiresAt,
    @Schema(description = "Only for SUCCEEDED.") Result result,
    @Schema(description = "Only for FAILED.") Failure error
) {
    @Schema(name = "JobVerificationResult", requiredProperties = {
        "matrixType", "dimension", "vectorsVerified", "allMatched"
    })
    public record Result(MatrixType matrixType, int dimension, int vectorsVerified, boolean allMatched) {}

    @Schema(name = "JobFailure", requiredProperties = {"code", "message"})
    public record Failure(FailureCode code, String message) {}

    public static JobStatusResponse from(JobSnapshot snapshot) {
        Result result = null;
        Failure error = null;
        if (snapshot.status() == JobStatus.SUCCEEDED) {
            var summary = snapshot.result();
            result = new Result(summary.matrixType(), summary.dimension(),
                summary.vectorsVerified(), summary.allMatched());
        } else if (snapshot.status() == JobStatus.FAILED) {
            var code = snapshot.failureCode();
            error = new Failure(code, switch (code) {
                case QUEUE_TIMEOUT -> "The job exceeded its queue time limit.";
                case EXECUTION_TIMEOUT -> "The job exceeded its execution time limit.";
                case EXECUTION_FAILED -> "The job could not be completed.";
            });
        }
        return new JobStatusResponse(snapshot.jobId(), JobSubmissionResponse.TYPE, snapshot.status(),
            snapshot.submittedAt(), snapshot.startedAt(), snapshot.completedAt(), snapshot.expiresAt(),
            result, error);
    }
}
