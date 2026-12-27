package io.github.bagpiper1458.cryptoflow.dto.job;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import io.github.bagpiper1458.cryptoflow.job.JobPage;

@Schema(requiredProperties = {"jobs", "page", "size", "totalElements", "totalPages", "hasNext", "activeCount"})
public record JobPageResponse(
    List<JobStatusResponse> jobs,
    @Schema(minimum = "0", maximum = "31") int page,
    @Schema(minimum = "1", maximum = "32") int size,
    @Schema(description = "Number of matching jobs across all pages.") int totalElements,
    int totalPages,
    boolean hasNext,
    @Schema(description = "All visible QUEUED and RUNNING jobs for this owner, before filtering or paging.")
    int activeCount
) {
    public JobPageResponse {
        jobs = List.copyOf(jobs);
    }

    public static JobPageResponse from(JobPage page) {
        return new JobPageResponse(page.jobs().stream().map(JobStatusResponse::from).toList(),
            page.page(), page.size(), page.totalElements(), page.totalPages(), page.hasNext(), page.activeCount());
    }
}
