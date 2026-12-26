package io.github.bagpiper1458.cryptoflow.job;

import java.time.Instant;
import java.util.UUID;

/**
 * Owner-scoped view. Times are absent until the corresponding event occurs.
 * Only SUCCEEDED carries a result and only FAILED carries a failure code.
 */
public record JobSnapshot(
    UUID jobId,
    JobStatus status,
    Instant submittedAt,
    Instant startedAt,
    Instant completedAt,
    Instant expiresAt,
    MatrixJobResult result,
    FailureCode failureCode
) {
    public enum FailureCode { QUEUE_TIMEOUT, EXECUTION_TIMEOUT, EXECUTION_FAILED }
}
