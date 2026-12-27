package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import io.github.bagpiper1458.cryptoflow.dto.job.JobPageResponse;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobListingTest {

    private static final JobListQuery ALL = new JobListQuery(0, 32, null);
    private static final MatrixJobResult RESULT =
        new MatrixJobResult(MatrixJobCommand.MatrixType.TOEPLITZ, 64, 2, true);
    private final AtomicLong ticks = new AtomicLong();
    private final JobRegistry registry = new JobRegistry(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), ticks::get);
    private final JobService jobs = new JobService(mock(BoundedJobExecutor.class), registry,
        (command, started) -> RESULT, task -> { throw new AssertionError("Unexpected submission"); });

    private UUID add(long owner, JobStatus status) {
        var ticket = registry.reserve(owner);
        var handle = mock(TaskHandle.class);
        if (status != QUEUED) {
            registry.start(ticket).orElseThrow();
        }
        switch (status) {
            case SUCCEEDED -> registry.succeed(ticket, RESULT);
            case FAILED -> registry.fail(ticket, FailureCode.EXECUTION_FAILED);
            case CANCELLED -> registry.cancel(ticket);
            case QUEUED, RUNNING -> { }
        }
        when(handle.isDone()).thenReturn(status != QUEUED && status != RUNNING);
        registry.bind(ticket, handle);
        return ticket.id();
    }

    @Test
    void emptyOrUnconfirmedJobsAreInvisibleEvenAfterAnEarlyOutcome() {
        var empty = new JobPage(List.of(), 0, 32, 0, 0, false, 0);
        assertEquals(empty, jobs.listOwned(1, ALL));
        var draft = registry.reserve(1);
        var early = registry.reserve(1);
        registry.start(early).orElseThrow();
        registry.succeed(early, RESULT);
        assertEquals(empty, jobs.listOwned(1, ALL));
        registry.reject(draft);
        var done = mock(TaskHandle.class);
        when(done.isDone()).thenReturn(true);
        registry.bind(early, done);
        assertEquals(List.of(jobs.findOwned(1, early.id()).orElseThrow()), jobs.listOwned(1, ALL).jobs());
        assertThrows(IllegalArgumentException.class, () -> jobs.listOwned(0, ALL));
    }

    @Test
    void filtersAllStatesWithoutCountingForeignJobsOrFilteringTheActiveCount() {
        add(2, RUNNING);
        add(2, FAILED);
        for (var state : List.of(SUCCEEDED, FAILED, CANCELLED, QUEUED, RUNNING)) {
            add(1, state);
        }
        assertEquals(5, jobs.listOwned(1, ALL).totalElements());
        for (var state : JobStatus.values()) {
            var page = jobs.listOwned(1, new JobListQuery(0, 1, state));
            assertEquals(1, page.totalElements());
            assertEquals(1, page.totalPages());
            assertEquals(2, page.activeCount());
            assertFalse(page.hasNext());
            var snapshot = page.jobs().getFirst();
            assertEquals(state, snapshot.status());
            assertEquals(snapshot, jobs.findOwned(1, snapshot.jobId()).orElseThrow());
            var dto = JobPageResponse.from(page).jobs().getFirst();
            assertEquals(state == SUCCEEDED, dto.result() != null);
            assertEquals(state == FAILED, dto.error() != null);
        }
        assertEquals(new JobPage(List.of(), 31, 32, 1, 1, false, 2),
            jobs.listOwned(1, new JobListQuery(31, 32, FAILED)));
        assertEquals(new JobPage(List.of(), 0, 10, 0, 0, false, 1),
            jobs.listOwned(2, new JobListQuery(0, 10, CANCELLED)));
    }

    @Test
    void ordersByTimeThenCanonicalTextAcrossTheUuidSignBoundary() {
        var low = new UUID(0, 0);
        var high = new UUID(-1, -1);
        var newer = new UUID(0, 1);
        var page = JobPage.from(List.of(queued(low, 0), queued(high, 0), queued(newer, 1)), ALL);
        assertEquals(List.of(newer, high, low), page.jobs().stream().map(JobSnapshot::jobId).toList());
    }

    private static JobSnapshot queued(UUID id, long second) {
        return new JobSnapshot(id, QUEUED, Instant.ofEpochSecond(second), null, null, null, null, null);
    }

    @Test
    void traversesAllRetainedJobsWithoutGapsAtEqualTimestamps() {
        var expected = new ArrayList<UUID>();
        for (int i = 0; i < 32; i++) {
            expected.add(add(1, SUCCEEDED));
        }
        expected.sort(Comparator.comparing(UUID::toString).reversed());
        for (int size : List.of(1, 10, 32)) {
            var seen = new ArrayList<UUID>();
            int pages = (32 + size - 1) / size;
            for (int i = 0; i < pages; i++) {
                var page = jobs.listOwned(1, new JobListQuery(i, size, null));
                assertEquals(32, page.totalElements());
                assertEquals(pages, page.totalPages());
                assertEquals(i + 1 < pages, page.hasNext());
                assertEquals(Math.min(size, 32 - i * size), page.jobs().size());
                page.jobs().forEach(job -> seen.add(job.jobId()));
            }
            assertEquals(expected, seen);
        }
    }

    @Test
    void filtersBeforePagingAndKeepsTheUnfilteredActiveCountOnEveryPage() {
        var ids = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            ids.add(add(1, SUCCEEDED));
            add(1, FAILED);
        }
        add(1, RUNNING);
        add(1, QUEUED);
        ids.sort(Comparator.comparing(UUID::toString).reversed());
        for (int i = 0; i < 3; i++) {
            var page = jobs.listOwned(1, new JobListQuery(i, 2, SUCCEEDED));
            assertEquals(ids.subList(i * 2, Math.min(i * 2 + 2, 5)),
                page.jobs().stream().map(JobSnapshot::jobId).toList());
            assertEquals(5, page.totalElements());
            assertEquals(3, page.totalPages());
            assertEquals(i < 2, page.hasNext());
            assertEquals(2, page.activeCount());
        }
    }

    @Test
    void expiresOnlyTerminalJobsAtTheExactBoundaryAndPreservesOldViews() {
        add(1, SUCCEEDED);
        var active = add(1, RUNNING);
        ticks.set(Duration.ofMinutes(5).toNanos() - 1);
        var before = jobs.listOwned(1, ALL);
        var response = JobPageResponse.from(before);
        ticks.incrementAndGet();
        var after = jobs.listOwned(1, ALL);
        assertEquals(1, after.totalElements());
        assertEquals(1, after.activeCount());
        assertEquals(active, after.jobs().getFirst().jobId());
        assertEquals(2, before.jobs().size());
        assertEquals(2, response.jobs().size());
        assertThrows(UnsupportedOperationException.class, () -> before.jobs().clear());
        assertThrows(UnsupportedOperationException.class, () -> response.jobs().clear());
        assertThrows(UnsupportedOperationException.class, () -> registry.snapshotsOwned(1).clear());
    }
}
