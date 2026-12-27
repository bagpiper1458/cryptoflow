package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation;
import io.github.bagpiper1458.cryptoflow.job.JobService.Rejection;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.STANDARD_1;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.CIRCULANT;
import static org.junit.jupiter.api.Assertions.*;

class JobServiceTest {

    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final MatrixJobCommand COMMAND = new MatrixJobCommand(CIRCULANT, 64, 1, STANDARD_1);
    private static final MatrixJobResult RESULT = new MatrixJobResult(CIRCULANT, 64, 1, true);

    private final AtomicLong ticks = new AtomicLong();
    private final JobRegistry registry = new JobRegistry(Clock.systemUTC(), ticks::get);
    private final CountDownLatch entered = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private final List<TaskHandle> handles = new ArrayList<>();
    private final BoundedJobExecutor executor = new BoundedJobExecutor(
        new JobProperties(1, 1, Duration.ofMillis(10), Duration.ofSeconds(2)));

    private JobService service(JobService.Verification verification) {
        return new JobService(executor, registry, verification, this::submit);
    }

    private TaskHandle submit(Runnable task) {
        TaskHandle handle = executor.submit(task);
        handles.add(handle);
        return handle;
    }

    private TaskHandle finishBeforeBinding(Runnable task) {
        TaskHandle handle = submit(task);
        try {
            handle.await(WAIT);
        } catch (ExecutionException expected) {
            assertInstanceOf(AssertionError.class, expected.getCause());
        } catch (Exception unexpected) {
            throw new AssertionError(unexpected);
        }
        return handle;
    }

    private static void await(CountDownLatch gate) throws InterruptedException {
        assertTrue(gate.await(15, TimeUnit.SECONDS), "Test gate was not released");
    }

    private static void gate(CountDownLatch latch) {
        try {
            await(latch);
        } catch (InterruptedException unexpected) {
            Thread.currentThread().interrupt();
            throw new AssertionError(unexpected);
        }
    }

    private MatrixJobResult blocked(MatrixJobCommand command, long start) throws InterruptedException {
        entered.countDown();
        await(release);
        return RESULT;
    }

    private static void rejected(JobService service, long owner, Rejection reason) {
        assertEquals(reason, assertThrows(SubmissionRejected.class,
            () -> service.submit(owner, COMMAND)).reason());
    }

    @AfterEach
    void cleanup() throws Exception {
        release.countDown();
        executor.shutdown();
        assertTrue(executor.isTerminated());
    }

    @Test
    void rejectsInvalidOwnersAndMissingCommands() {
        var service = new JobService(executor);
        assertThrows(IllegalArgumentException.class, () -> service.submit(0, COMMAND));
        assertThrows(IllegalArgumentException.class, () -> service.submit(-1, COMMAND));
        assertThrows(IllegalArgumentException.class, () -> service.findOwned(-1, UUID.randomUUID()));
        assertThrows(NullPointerException.class, () -> service.submit(1, null));
        assertThrows(NullPointerException.class, () -> service.findOwned(1, null));
    }

    @Test
    void refusesInvalidInputAndBothCompletedOutcomes() {
        var jobs = new JobService(executor, registry, (command, start) -> {
            if (command.vectorCount() == 2) {
                throw new IllegalStateException();
            }
            return RESULT;
        }, this::finishBeforeBinding);
        assertThrows(IllegalArgumentException.class, () -> jobs.cancelOwned(0, UUID.randomUUID()));
        assertThrows(NullPointerException.class, () -> jobs.cancelOwned(1, null));
        var success = jobs.submit(1, COMMAND);
        var failure = jobs.submit(1, new MatrixJobCommand(CIRCULANT, 64, 2, STANDARD_1));
        for (var id : List.of(success, failure)) {
            var before = jobs.findOwned(1, id).orElseThrow();
            assertEquals(id == success ? SUCCEEDED : FAILED, before.status());
            assertEquals(Cancellation.Refused.NOT_CANCELLABLE, jobs.cancelOwned(1, id));
            assertEquals(before, jobs.findOwned(1, id).orElseThrow());
            assertEquals(Cancellation.Refused.NOT_FOUND, jobs.cancelOwned(2, id));
        }
    }

    @Test
    void publicCancellationReleasesOneActiveSlotButRetainsAllOutcomesToTheBoundary() throws Exception {
        var jobs = service(this::blocked);
        jobs.submit(2, COMMAND);
        await(entered);
        for (int i = 0; i < 32; i++) {
            UUID id = jobs.submit(1, COMMAND);
            var confirmed = assertInstanceOf(Cancellation.Confirmed.class, jobs.cancelOwned(1, id));
            assertEquals(CANCELLED, confirmed.snapshot().status());
            assertNull(confirmed.snapshot().startedAt());
            assertEquals(confirmed, jobs.cancelOwned(1, id));
            assertEquals(0, jobs.listOwned(1, new JobListQuery(0, 1, null)).activeCount());
        }
        rejected(jobs, 1, Rejection.RETAINED_LIMIT);
        var first = jobs.listOwned(1, new JobListQuery(0, 1, null)).jobs().getFirst();
        ticks.set(Duration.ofMinutes(5).toNanos() - 1);
        assertEquals(new Cancellation.Confirmed(first), jobs.cancelOwned(1, first.jobId()));
        rejected(jobs, 1, Rejection.RETAINED_LIMIT);
        ticks.incrementAndGet();
        assertEquals(Cancellation.Refused.NOT_FOUND, jobs.cancelOwned(1, first.jobId()));
        var replacement = jobs.submit(1, COMMAND);
        assertEquals(QUEUED, jobs.findOwned(1, replacement).orElseThrow().status());
        release.countDown();
        handles.getLast().await(WAIT);
    }

    @Test
    void immediateCompletionBeforeBindingPreservesResultAndOwnership() {
        var service = new JobService(executor, registry, (command, start) -> RESULT,
            this::finishBeforeBinding);
        UUID id = service.submit(1, COMMAND);
        var snapshot = service.findOwned(1, id).orElseThrow();
        assertEquals(SUCCEEDED, snapshot.status());
        assertEquals(id, snapshot.jobId());
        assertEquals(RESULT, snapshot.result());
        assertTrue(service.findOwned(2, id).isEmpty());
        assertTrue(service.findOwned(1, UUID.randomUUID()).isEmpty());
    }

    @Test
    void immediateExceptionalFutureWithoutPublicationIsSanitized() {
        var service = new JobService(executor, registry, (command, start) -> RESULT,
            task -> finishBeforeBinding(() -> { throw new AssertionError("internal detail"); }));
        UUID id = service.submit(1, COMMAND);
        var failure = service.findOwned(1, id).orElseThrow();
        assertEquals(FAILED, failure.status());
        assertEquals(FailureCode.EXECUTION_FAILED, failure.failureCode());
        assertNull(failure.result());
        assertFalse(failure.toString().contains("internal detail"));
        assertNull(failure.startedAt());
    }

    @Test
    void failureAndTimeoutDoNotPoisonWorkerOrLeakQuota() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        var service = new JobService(executor, registry, (command, start) -> {
            return switch (runs.incrementAndGet()) {
                case 1 -> throw new IllegalStateException("internal detail");
                case 2 -> throw new TimeoutException();
                case 3 -> throw new AssertionError("unexpected worker error");
                default -> new MatrixJobResult(CIRCULANT, 64, 1, false);
            };
        }, this::finishBeforeBinding);
        for (FailureCode code : List.of(FailureCode.EXECUTION_FAILED, FailureCode.EXECUTION_TIMEOUT,
                FailureCode.EXECUTION_FAILED)) {
            var failure = service.findOwned(1, service.submit(1, COMMAND)).orElseThrow();
            assertEquals(FAILED, failure.status());
            assertEquals(code, failure.failureCode());
            assertFalse(failure.toString().contains("internal detail"));
            assertNotNull(failure.startedAt());
        }
        handles.getFirst().await(Duration.ZERO);
        var comparison = service.findOwned(1, service.submit(1, COMMAND)).orElseThrow();
        assertEquals(SUCCEEDED, comparison.status());
        assertFalse(comparison.result().allMatched());
        assertEquals(4, runs.get());
    }

    @Test
    void pendingOutcomeDoesNotReleaseQuotaWhileTaskBodyIsStillRunning() throws Exception {
        var service = new JobService(executor, registry, (command, start) -> RESULT,
            task -> submit(() -> {
                task.run();
                entered.countDown();
                gate(release);
            }));
        UUID first = service.submit(1, COMMAND);
        await(entered);
        assertEquals(RUNNING, service.findOwned(1, first).orElseThrow().status());
        UUID second = service.submit(1, COMMAND);
        assertEquals(QUEUED, service.findOwned(1, second).orElseThrow().status());
        rejected(service, 1, Rejection.ACTIVE_LIMIT);
        release.countDown();
        handles.getFirst().await(WAIT);
        handles.getLast().await(WAIT);
        assertEquals(SUCCEEDED, service.findOwned(1, first).orElseThrow().status());
        assertEquals(SUCCEEDED, service.findOwned(1, second).orElseThrow().status());
    }

    @Test
    void saturationRollsBackEveryReservationAndDoesNotRunRejectedWork() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        var service = service((command, start) -> {
            runs.incrementAndGet();
            return blocked(command, start);
        });
        service.submit(1, COMMAND);
        await(entered);
        service.submit(1, COMMAND);
        for (int i = 0; i < 40; i++) {
            rejected(service, 2, Rejection.SATURATED);
        }
        assertEquals(1, runs.get());
        release.countDown();
        handles.get(1).await(WAIT);
        UUID accepted = service.submit(2, COMMAND);
        handles.getLast().await(WAIT);
        assertEquals(SUCCEEDED, service.findOwned(2, accepted).orElseThrow().status());
        assertEquals(3, runs.get());
    }

    @Test
    void queueTimeoutIsCheckedOnDispatchAndDoesNotStartVerification() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        var service = service((command, start) -> {
            runs.incrementAndGet();
            return blocked(command, start);
        });
        service.submit(1, COMMAND);
        await(entered);
        UUID queued = service.submit(1, COMMAND);
        ticks.set(Duration.ofSeconds(30).toNanos());
        assertEquals(QUEUED, service.findOwned(1, queued).orElseThrow().status());
        rejected(service, 1, Rejection.ACTIVE_LIMIT);
        release.countDown();
        handles.getLast().await(WAIT);
        var snapshot = service.findOwned(1, queued).orElseThrow();
        assertEquals(FAILED, snapshot.status());
        assertEquals(FailureCode.QUEUE_TIMEOUT, snapshot.failureCode());
        assertNull(snapshot.startedAt());
        assertEquals(1, runs.get());
    }

    @Test
    void shutdownInterruptsRunningJobAndDrainsQueuedJobExactlyOnce() throws Exception {
        var service = service(this::blocked);
        UUID running = service.submit(1, COMMAND);
        await(entered);
        UUID queued = service.submit(1, COMMAND);
        service.shutdown();
        var report = executor.shutdown();
        assertEquals(List.of(handles.getLast()), report.neverStartedTasks());
        var first = service.findOwned(1, running).orElseThrow();
        var second = service.findOwned(1, queued).orElseThrow();
        assertEquals(CANCELLED, first.status());
        assertNotNull(first.startedAt());
        assertEquals(CANCELLED, second.status());
        assertNull(second.startedAt());
        assertTrue(executor.isTerminated());
        rejected(service, 2, Rejection.SHUTDOWN);
        service.shutdown();
        assertEquals(first, service.findOwned(1, running).orElseThrow());
        assertEquals(second, service.findOwned(1, queued).orElseThrow());
    }

    @Test
    void handleCanBeCancelledBeforeServiceSeesTheReport() throws Exception {
        var service = service(this::blocked);
        service.submit(1, COMMAND);
        await(entered);
        UUID queued = service.submit(1, COMMAND);
        var report = executor.shutdown();
        assertEquals(List.of(handles.getLast()), report.neverStartedTasks());
        var observed = service.findOwned(1, queued).orElseThrow();
        assertEquals(CANCELLED, observed.status());
        service.shutdown();
        assertEquals(observed, service.findOwned(1, queued).orElseThrow());
    }

    @Test
    void reportCanArriveTwiceBeforeTheSubmittingThreadBindsItsHandle() throws Exception {
        var binding = new CountDownLatch(1);
        var service = new JobService(executor, registry, this::blocked, task -> {
            TaskHandle handle = submit(task);
            if (handles.size() == 2) {
                binding.countDown();
                gate(release);
            }
            return handle;
        });
        service.submit(1, COMMAND);
        await(entered);
        FutureTask<UUID> call = new FutureTask<>(() -> service.submit(2, COMMAND));
        Thread caller = Thread.ofPlatform().start(call);
        try {
            await(binding);
            service.shutdown();
            service.shutdown();
            assertEquals(List.of(handles.getLast()), executor.shutdown().neverStartedTasks());
            ticks.set(Duration.ofMinutes(4).toNanos());
            release.countDown();
            UUID id = call.get(WAIT.toNanos(), TimeUnit.NANOSECONDS);
            var snapshot = service.findOwned(2, id).orElseThrow();
            assertEquals(CANCELLED, snapshot.status());
            assertNull(snapshot.startedAt());
            service.shutdown();
            assertEquals(new Cancellation.Confirmed(snapshot), service.cancelOwned(2, id));
            assertEquals(snapshot, service.findOwned(2, id).orElseThrow());
            ticks.set(Duration.ofMinutes(5).toNanos());
            assertTrue(service.findOwned(2, id).isEmpty());
        } finally {
            release.countDown();
            assertTrue(caller.join(WAIT));
        }
    }

    @Test
    void shutdownBetweenReservationAndExecutorAdmissionRemovesReservation() throws Exception {
        var service = new JobService(executor, registry, this::blocked, task -> {
            entered.countDown();
            gate(release);
            return submit(task);
        });
        FutureTask<Void> call = new FutureTask<>(() -> {
            rejected(service, 1, Rejection.SHUTDOWN);
            return null;
        });
        Thread caller = Thread.ofPlatform().start(call);
        try {
            await(entered);
            service.shutdown();
            release.countDown();
            call.get(WAIT.toNanos(), TimeUnit.NANOSECONDS);
            assertTrue(handles.isEmpty());
            assertEquals(Map.of(), ReflectionTestUtils.getField(registry, "entries"));
        } finally {
            release.countDown();
            assertTrue(caller.join(WAIT));
        }
    }

    @Test
    void incompleteShutdownDoesNotClaimCancellationUntilTaskExits() throws Exception {
        var shortWait = new BoundedJobExecutor(
            new JobProperties(1, 1, Duration.ofMillis(5), Duration.ofMillis(10)));
        CountDownLatch interrupted = new CountDownLatch(1);
        var service = new JobService(shortWait, registry, (command, start) -> {
            try {
                return blocked(command, start);
            } catch (InterruptedException stop) {
                interrupted.countDown();
                await(release);
                throw stop;
            }
        }, task -> {
            TaskHandle handle = shortWait.submit(task);
            handles.add(handle);
            return handle;
        });
        try {
            UUID id = service.submit(1, COMMAND);
            await(entered);
            service.shutdown();
            await(interrupted);
            assertFalse(shortWait.shutdown().terminated());
            assertEquals(RUNNING, service.findOwned(1, id).orElseThrow().status());
            release.countDown();
            handles.getFirst().await(WAIT);
            assertEquals(CANCELLED, service.findOwned(1, id).orElseThrow().status());
        } finally {
            release.countDown();
            shortWait.shutdown();
            long end = System.nanoTime() + WAIT.toNanos();
            while (!shortWait.isTerminated() && end - System.nanoTime() > 0) {
                Thread.yield();
            }
            assertTrue(shortWait.isTerminated());
        }
    }
}
