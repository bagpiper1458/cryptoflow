package io.github.bagpiper1458.cryptoflow.job;

import java.util.Comparator;
import java.util.List;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.QUEUED;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.RUNNING;

public record JobPage(List<JobSnapshot> jobs, int page, int size, int totalElements,
                      int totalPages, boolean hasNext, int activeCount) {

    private static final Comparator<JobSnapshot> NEWEST_FIRST = Comparator
        .comparing(JobSnapshot::submittedAt)
        .thenComparing(job -> job.jobId().toString())
        .reversed();

    public JobPage {
        jobs = List.copyOf(jobs);
    }

    static JobPage from(List<JobSnapshot> visible, JobListQuery query) {
        int active = 0;
        for (var job : visible) {
            if (job.status() == QUEUED || job.status() == RUNNING) {
                active++;
            }
        }
        var matches = visible.stream()
            .filter(job -> query.status() == null || job.status() == query.status())
            .sorted(NEWEST_FIRST)
            .toList();
        int total = matches.size();
        int pages = Math.ceilDiv(total, query.size());
        int from = Math.min(query.page() * query.size(), total);
        int to = Math.min(from + query.size(), total);
        return new JobPage(matches.subList(from, to), query.page(), query.size(),
            total, pages, to < total, active);
    }
}
