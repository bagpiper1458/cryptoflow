package io.github.bagpiper1458.cryptoflow.job;

/** A null status selects all visible jobs. */
public record JobListQuery(int page, int size, JobStatus status) {
    public JobListQuery {
        if (page < 0 || page > 31 || size < 1 || size > 32) {
            throw new IllegalArgumentException("Invalid job page or size");
        }
    }
}
