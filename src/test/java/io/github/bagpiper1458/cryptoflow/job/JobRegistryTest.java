package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.CancellationOrigin;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.QueuedCancellation;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.ShutdownReport;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobRegistry.Ticket;
import io.github.bagpiper1458.cryptoflow.job.JobService.Rejection;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobRegistryTest {

    private static final long TTL = Duration.ofMinutes(5).toNanos();
    private static final long QUEUE = Duration.ofSeconds(30).toNanos();
    private static final MatrixJobResult RESULT =
        new MatrixJobResult(MatrixJobCommand.MatrixType.CIRCULANT, 64, 1, true);

    private final AtomicLong ticks = new AtomicLong();
    private final JobRegistry registry = new JobRegistry(
        Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), ticks::get);

    private static TaskHandle done() {
        TaskHandle handle = mock(TaskHandle.class);
        when(handle.isDone()).thenReturn(true);
        return handle;
    }

    private JobSnapshot snapshot(Ticket ticket) {
        return registry.findOwned(1, ticket.id()).orElseThrow();
    }

    private void assertRejected(long owner, Rejection reason) {
        assertEquals(reason, assertThrows(SubmissionRejected.class,
            () -> registry.reserve(owner)).reason());
    }

    private void assertDetached(Ticket ticket) {
        var entries = (Map<?, ?>) ReflectionTestUtils.getField(registry, "entries");
        assertNotNull(entries);
        Object entry = entries.get(ticket.id());
        assertNull(ReflectionTestUtils.getField(entry, "handle"));
        assertNull(ReflectionTestUtils.getField(entry, "pending"));
    }

    @Test
    void reservationsArePrivateAndRequireTheExactTicket() {
        Ticket ticket = registry.reserve(1);
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
        assertThrows(IllegalStateException.class, () -> registry.reject(new Ticket(ticket.id())));
        registry.reject(ticket);
        assertThrows(IllegalStateException.class, () -> registry.start(ticket));
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
    }

    @Test
    void enforcesTransitionsAndHoldsActiveQuotaUntilTheTaskReturns() {
        Ticket ticket = registry.reserve(1);
        TaskHandle handle = mock(TaskHandle.class);
        registry.bind(ticket, handle);
        assertEquals(QUEUED, snapshot(ticket).status());
        assertThrows(IllegalStateException.class, () -> registry.reject(ticket));
        assertThrows(IllegalStateException.class, () -> registry.bind(ticket, handle));
        assertThrows(IllegalStateException.class, () -> registry.succeed(ticket, RESULT));
        assertThrows(IllegalStateException.class, () -> registry.cancel(ticket));
        assertEquals(0L, registry.start(ticket).orElseThrow());
        assertThrows(IllegalStateException.class, () -> registry.start(ticket));
        assertThrows(IllegalArgumentException.class, () -> registry.fail(ticket, FailureCode.QUEUE_TIMEOUT));
        registry.succeed(ticket, RESULT);
        assertThrows(IllegalStateException.class, () -> registry.fail(ticket, FailureCode.EXECUTION_FAILED));
        assertEquals(RUNNING, snapshot(ticket).status());
        assertNull(snapshot(ticket).result());
        registry.reserve(1);
        assertRejected(1, Rejection.ACTIVE_LIMIT);

        when(handle.isDone()).thenReturn(true);
        registry.reserve(1);
        JobSnapshot finished = snapshot(ticket);
        assertEquals(SUCCEEDED, finished.status());
        assertEquals(RESULT, finished.result());
        assertNull(finished.failureCode());
        assertDetached(ticket);
        assertThrows(IllegalStateException.class, () -> registry.start(ticket));
        assertThrows(IllegalStateException.class, () -> registry.succeed(ticket, RESULT));
        assertThrows(IllegalStateException.class, () -> registry.cancel(ticket));
        assertEquals(finished, snapshot(ticket));
    }

    @Test
    void honorsExactDispatchDeadlineAcrossMonotonicCounterWrap() {
        ticks.set(Long.MAX_VALUE - 100);
        Ticket before = registry.reserve(1);
        Ticket boundary = registry.reserve(1);
        ticks.addAndGet(QUEUE - 1);
        assertTrue(registry.start(before).isPresent());
        ticks.incrementAndGet();
        assertTrue(registry.start(boundary).isEmpty());
        assertThrows(IllegalStateException.class, () -> registry.start(boundary));
        registry.bind(boundary, done());
        assertEquals(FAILED, snapshot(boundary).status());
        assertNull(snapshot(boundary).startedAt());
        assertEquals(FailureCode.QUEUE_TIMEOUT, snapshot(boundary).failureCode());
    }

    @Test
    void neverEvictsActiveJobsEvenAfterRetentionAndQueueLimits() {
        Ticket ticket = registry.reserve(1);
        registry.bind(ticket, mock(TaskHandle.class));
        Ticket other = registry.reserve(1);
        registry.start(other);
        ticks.set(2 * TTL);
        assertEquals(QUEUED, snapshot(ticket).status());
        assertRejected(1, Rejection.ACTIVE_LIMIT);
    }

    @Test
    void expiryUsesOutcomeTimeEvenWhenBindingIsLate() {
        Ticket ticket = registry.reserve(1);
        registry.start(ticket);
        ticks.set(123);
        registry.succeed(ticket, RESULT);
        ticks.addAndGet(TTL);
        registry.bind(ticket, done());
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
        assertThrows(IllegalStateException.class, () -> registry.bind(ticket, done()));
    }

    @Test
    void wallClockJumpsDoNotAffectTimeBudgets() {
        Clock wall = mock(Clock.class);
        Instant initial = Instant.parse("2026-01-01T00:00:00Z");
        when(wall.instant()).thenReturn(initial, initial.plusSeconds(500), initial.minusSeconds(600));
        var jobs = new JobRegistry(wall, ticks::get);
        Ticket ticket = jobs.reserve(1);
        assertTrue(jobs.start(ticket).isPresent());
        jobs.fail(ticket, FailureCode.EXECUTION_TIMEOUT);
        jobs.bind(ticket, done());
        ticks.set(TTL - 1);
        JobSnapshot snapshot = jobs.findOwned(1, ticket.id()).orElseThrow();
        assertEquals(initial, snapshot.submittedAt());
        assertEquals(initial.plusSeconds(500), snapshot.startedAt());
        assertEquals(initial.minusSeconds(600), snapshot.completedAt());
        assertEquals(initial.minusSeconds(300), snapshot.expiresAt());
        ticks.incrementAndGet();
        assertTrue(jobs.findOwned(1, ticket.id()).isEmpty());
    }

    @Test
    void retainedLimitIncludesActiveJobsAndRecoversAtExpiry() {
        for (int i = 0; i < 31; i++) {
            Ticket ticket = registry.reserve(1);
            registry.start(ticket);
            registry.cancel(ticket);
            registry.bind(ticket, done());
            assertEquals(CANCELLED, snapshot(ticket).status());
            assertThrows(IllegalStateException.class, () -> registry.start(ticket));
        }
        registry.reserve(1);
        ticks.set(TTL - 1);
        assertRejected(1, Rejection.RETAINED_LIMIT);
        registry.reserve(2);
        ticks.incrementAndGet();
        registry.reserve(1);
        assertRejected(1, Rejection.ACTIVE_LIMIT);
    }

    @Test
    void globalCapacityRecoversAfterRejectionAndExpiration() {
        Ticket completed = registry.reserve(1);
        registry.start(completed);
        registry.fail(completed, FailureCode.EXECUTION_FAILED);
        registry.bind(completed, done());
        for (int owner = 2; owner <= 255; owner++) {
            registry.reserve(owner);
        }
        Ticket last = registry.reserve(256);
        assertRejected(257, Rejection.GLOBAL_CAPACITY);
        registry.reject(last);
        registry.reserve(257);
        assertRejected(258, Rejection.GLOBAL_CAPACITY);
        ticks.set(TTL);
        registry.reserve(258);
        assertTrue(registry.findOwned(1, completed.id()).isEmpty());
        assertRejected(259, Rejection.GLOBAL_CAPACITY);
    }

    @Test
    void simultaneousRequestsCannotOverbookAnOwner() throws Exception {
        int count = 8;
        var barrier = new CyclicBarrier(count);
        var calls = new ArrayList<FutureTask<Boolean>>();
        var threads = new ArrayList<Thread>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        try {
            for (int i = 0; i < count; i++) {
                var call = new FutureTask<Boolean>(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        registry.reserve(1);
                        return true;
                    } catch (SubmissionRejected rejected) {
                        assertEquals(Rejection.ACTIVE_LIMIT, rejected.reason());
                        return false;
                    }
                });
                calls.add(call);
                threads.add(Thread.ofPlatform().start(call));
            }
            int admitted = 0;
            for (var call : calls) {
                if (call.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                    admitted++;
                }
            }
            assertEquals(2, admitted);
        } finally {
            threads.forEach(Thread::interrupt);
            for (Thread thread : threads) {
                assertTrue(thread.join(Duration.ofSeconds(2)));
            }
        }
    }

    @Test
    void classifiesMissingAndExceptionalOutcomesWithoutRetainingHandles() throws Exception {
        Ticket missing = registry.reserve(1);
        registry.start(missing);
        registry.bind(missing, done());
        assertEquals(FailureCode.EXECUTION_FAILED, snapshot(missing).failureCode());
        assertDetached(missing);

        Ticket thrown = registry.reserve(1);
        TaskHandle handle = done();
        doThrow(new ExecutionException(new IllegalStateException())).when(handle).await(Duration.ZERO);
        registry.bind(thrown, handle);
        assertEquals(FAILED, snapshot(thrown).status());
        assertEquals(FailureCode.EXECUTION_FAILED, snapshot(thrown).failureCode());
        assertDetached(thrown);
    }

    @Test
    void interruptedAndTimedOutPollsLeaveCompletionForAnotherObserver() throws Exception {
        Ticket ticket = registry.reserve(1);
        registry.start(ticket);
        registry.succeed(ticket, RESULT);
        TaskHandle handle = done();
        doThrow(new InterruptedException()).doThrow(new TimeoutException()).doNothing()
            .when(handle).await(Duration.ZERO);
        try {
            registry.bind(ticket, handle);
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertEquals(RUNNING, snapshot(ticket).status());
        assertEquals(SUCCEEDED, snapshot(ticket).status());
    }

    @Test
    void cancelledBeforeReportIsNeverClassifiedAsFailed() throws Exception {
        Ticket ticket = registry.reserve(1);
        TaskHandle handle = done();
        when(handle.cancellationOrigin()).thenReturn(CancellationOrigin.SHUTDOWN_DRAIN);
        doThrow(new CancellationException()).when(handle).await(Duration.ZERO);
        registry.bind(ticket, handle);
        JobSnapshot cancelled = snapshot(ticket);
        assertEquals(CANCELLED, cancelled.status());
        assertNull(cancelled.failureCode());
        assertNull(cancelled.startedAt());
        var report = new ShutdownReport(true, true, false, List.of(handle));
        ticks.set(TTL - 1);
        registry.reconcile(report);
        registry.reconcile(report);
        assertEquals(cancelled, snapshot(ticket));
        assertDetached(ticket);
        ticks.incrementAndGet();
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
    }

    @Test
    void reportBeforeBindingDoesNotExtendRetentionOrKeepUnrelatedHandles() throws Exception {
        Ticket ticket = registry.reserve(1);
        TaskHandle handle = done();
        TaskHandle unrelated = mock(TaskHandle.class);
        when(handle.cancellationOrigin()).thenReturn(CancellationOrigin.SHUTDOWN_DRAIN);
        doThrow(new CancellationException()).when(handle).await(Duration.ZERO);
        var report = new ShutdownReport(true, true, false, List.of(unrelated, handle));
        registry.reconcile(report);
        ticks.set(TTL - 1);
        registry.reconcile(report);
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
        registry.bind(ticket, handle);
        registry.reconcile(report);
        registry.reconcile(report);
        assertEquals(CANCELLED, snapshot(ticket).status());
        assertDetached(ticket);
        verifyNoInteractions(unrelated);
        ticks.incrementAndGet();
        registry.reconcile(report);
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
    }

    @Test
    void publicOriginAloneCannotFinishAJobAndDoesNotUseTheDrainClock() throws Exception {
        var ticket = registry.reserve(1);
        var handle = mock(TaskHandle.class);
        when(handle.cancellationOrigin()).thenReturn(CancellationOrigin.PUBLIC_REMOVAL);
        registry.bind(ticket, handle);
        registry.reconcile(new ShutdownReport(true, true, false, List.of(mock(TaskHandle.class))));
        assertEquals(QUEUED, snapshot(ticket).status());
        ticks.set(TTL - 1);
        when(handle.isDone()).thenReturn(true);
        doThrow(new CancellationException()).when(handle).await(Duration.ZERO);
        assertEquals(CANCELLED, snapshot(ticket).status());
        assertDetached(ticket);
        ticks.set(2 * TTL - 2);
        assertEquals(CANCELLED, snapshot(ticket).status());
        ticks.incrementAndGet();
        assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
    }

    @Test
    void unconfirmedReservationAndStaleCandidateCannotChangeAnotherEntry() throws Exception {
        var ticket = registry.reserve(1);
        assertEquals(JobService.Cancellation.Refused.NOT_FOUND,
            registry.cancelOwned(1, ticket.id(), h -> fail("Unbound job")));
        var handle = mock(TaskHandle.class);
        registry.bind(ticket, handle);
        when(handle.cancellationOrigin()).thenReturn(CancellationOrigin.PUBLIC_REMOVAL);
        doThrow(new CancellationException()).when(handle).await(Duration.ZERO);
        var result = registry.cancelOwned(1, ticket.id(), candidate -> {
            assertSame(handle, candidate);
            when(handle.isDone()).thenReturn(true);
            assertEquals(CANCELLED, snapshot(ticket).status());
            ticks.addAndGet(TTL);
            assertTrue(registry.findOwned(1, ticket.id()).isEmpty());
            return QueuedCancellation.CANCELLED;
        });
        assertEquals(JobService.Cancellation.Refused.NOT_FOUND, result);
        assertTrue(registry.snapshotsOwned(1).isEmpty());
        assertTrue(registry.snapshotsOwned(2).isEmpty());
    }

    @Test
    void missingProvenanceDoesNotInventPublicSuccess() throws Exception {
        var ticket = registry.reserve(1);
        var handle = done();
        doThrow(new CancellationException()).when(handle).await(Duration.ZERO);
        assertThrows(IllegalStateException.class, () -> registry.bind(ticket, handle));
        registry.reconcile(new ShutdownReport(true, true, false, List.of(handle)));
        assertEquals(CANCELLED, snapshot(ticket).status());
    }

    @Test
    void reportResolvesBoundHandleOnceEvenDuringAnotherObservation() throws Exception {
        Ticket ticket = registry.reserve(1);
        TaskHandle handle = done();
        var report = new ShutdownReport(true, true, false, List.of(handle));
        doAnswer(call -> {
            registry.reconcile(report);
            throw new ExecutionException(new IllegalStateException());
        }).when(handle).await(Duration.ZERO);
        registry.bind(ticket, handle);
        registry.reconcile(report);
        assertEquals(CANCELLED, snapshot(ticket).status());
        assertDetached(ticket);
        registry.reserve(1);
        registry.reserve(1);
        assertRejected(1, Rejection.ACTIVE_LIMIT);
    }
}
