package io.github.bagpiper1458.cryptoflow.job;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class JobListingConcurrencyTest {

    private static final JobListQuery ALL = new JobListQuery(0, 10, null);

    @Test
    void concurrentSubmissionsAndReadersSeeOnlyConfirmedOwnedJobs() throws Exception {
        try (var h = new Harness(2, 4)) {
            var release = new CountDownLatch(1);
            var started = new CountDownLatch(2);
            h.verify = (command, tick) -> {
                started.countDown();
                await(release);
                return h.processor.verify(command, tick);
            };
            List<UUID> ids;
            try {
                ids = race(8, WAIT, i -> {
                    long owner = i % 2 + 1;
                    if (i < 4) {
                        return h.jobs.submit(owner, command(i + 1));
                    }
                    var page = h.jobs.listOwned(owner, ALL);
                    assertEquals(page.jobs().size(), page.activeCount());
                    assertEquals(page.activeCount(), page.totalElements());
                    assertTrue(page.activeCount() <= 2);
                    for (var job : page.jobs()) {
                        assertTrue(h.jobs.findOwned(owner, job.jobId()).isPresent());
                    }
                    return null;
                });
                await(started);
                for (int i = 0; i < 2; i++) {
                    var page = h.jobs.listOwned(i + 1, ALL);
                    assertEquals(2, page.activeCount());
                    assertEquals(Set.of(ids.get(i), ids.get(i + 2)),
                        page.jobs().stream().map(JobSnapshot::jobId).collect(Collectors.toSet()));
                }
            } finally {
                release.countDown();
            }
            h.finish();
            for (int i = 0; i < 2; i++) {
                var page = h.jobs.listOwned(i + 1, new JobListQuery(0, 1, SUCCEEDED));
                assertEquals(0, page.activeCount());
                assertEquals(2, page.totalElements());
                assertEquals(2, page.totalPages());
                assertTrue(page.hasNext());
                assertEquals(1, page.jobs().size());
            }
        }
    }

    @Test
    void pendingOutcomeStaysActiveUntilReturnAndRacingPagesRemainCoherent() throws Exception {
        try (var h = new Harness(1, 1)) {
            var published = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            h.dispatch = task -> {
                task.run();
                published.countDown();
                await(release);
            };
            var success = new JobListQuery(0, 1, SUCCEEDED);
            try {
                var id = h.jobs.submit(1, command(1));
                await(published);
                assertEquals(RUNNING, h.jobs.listOwned(1, ALL).jobs().getFirst().status());
                assertEquals(new JobPage(List.of(), 0, 1, 0, 0, false, 1), h.jobs.listOwned(1, success));
                race(6, WAIT, i -> {
                    if (i == 0) {
                        release.countDown();
                        h.finish();
                    }
                    var page = h.jobs.listOwned(1, success);
                    assertEquals(1, page.activeCount() + page.totalElements());
                    assertEquals(page.totalElements(), page.totalPages());
                    assertEquals(page.totalElements(), page.jobs().size());
                    assertFalse(page.hasNext());
                    for (var job : page.jobs()) {
                        assertEquals(id, job.jobId());
                        assertEquals(SUCCEEDED, job.status());
                    }
                    return page;
                });
                assertEquals(1, h.jobs.listOwned(1, success).totalElements());
            } finally {
                release.countDown();
            }
        }
    }
}
