package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation.Refused;

import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.CancellationOrigin.*;
import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.QueuedCancellation;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class JobCancellationConcurrencyTest {

    static final JobListQuery ALL = new JobListQuery(0, 32, null);

    // Unlike the shutdown-only harness, public removals must never appear in a drain report.
    static final class Fixture implements AutoCloseable {
        final AtomicLong ticks = new AtomicLong();
        final JobRegistry registry = new JobRegistry(Clock.systemUTC(), ticks::get);
        final BoundedJobExecutor pool = new BoundedJobExecutor(
            new JobProperties(1, 3, WAIT, Duration.ofSeconds(3)));
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicReference<Thread> worker = new AtomicReference<>();
        final ConcurrentLinkedQueue<Integer> calls = new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<TaskHandle> handles = new ConcurrentLinkedQueue<>();
        final MatrixJobProcessor processor = new MatrixJobProcessor(ticks::get);
        Consumer<Runnable> dispatch = Runnable::run;
        JobService.Verification verify = (cmd, start) -> {
            if (cmd.vectorCount() == 1) {
                entered.countDown();
                await(release);
            }
            return processor.verify(cmd, start);
        };
        final JobService jobs = new JobService(pool, registry, (cmd, start) -> {
            calls.add(cmd.vectorCount());
            return verify.verify(cmd, start);
        }, task -> {
            var handle = pool.submit(() -> {
                worker.set(Thread.currentThread());
                dispatch.accept(task);
            });
            handles.add(handle);
            return handle;
        });

        UUID block() {
            var id = jobs.submit(1, command(1));
            await(entered);
            return id;
        }

        JobSnapshot snapshot(long owner, UUID id) {
            return jobs.findOwned(owner, id).orElseThrow();
        }

        @Override
        public void close() throws Exception {
            release.countDown();
            jobs.shutdown();
            var report = pool.shutdown();
            assertAll(() -> assertTrue(report.terminated()),
                () -> assertTrue(worker.get().join(WAIT)),
                () -> assertAll(handles.stream().map(handle -> (Executable) () -> {
                    try {
                        handle.await(Duration.ZERO);
                        assertNull(handle.cancellationOrigin());
                    } catch (CancellationException cancelled) {
                        assertNotNull(handle.cancellationOrigin());
                        assertEquals(handle.cancellationOrigin() == SHUTDOWN_DRAIN,
                            report.neverStartedTasks().contains(handle));
                    }
                })));
        }
    }

    @Test
    void concurrentCandidatesRemoveExactlyOnceAndOneReplacementFitsOwnerQuota() throws Exception {
        try (var f = new Fixture()) {
            f.block();
            var target = f.jobs.submit(1, command(2));
            var ready = new CyclicBarrier(4);
            var winners = new AtomicInteger();
            var outcomes = race(4, WAIT, i -> f.registry.cancelOwned(1, target, handle -> {
                try {
                    ready.await(10, TimeUnit.SECONDS);
                } catch (Exception failure) {
                    throw new AssertionError(failure);
                }
                var result = f.pool.tryCancelQueued(handle);
                if (result == QueuedCancellation.CANCELLED) {
                    winners.incrementAndGet();
                }
                return result;
            }));
            assertEquals(1, winners.get());
            var cancelled = new Cancellation.Confirmed(f.snapshot(1, target));
            assertEquals(CANCELLED, cancelled.snapshot().status());
            assertTrue(outcomes.contains(cancelled));
            assertTrue(outcomes.stream().allMatch(r -> cancelled.equals(r) || r == Refused.NOT_CANCELLABLE));
            assertEquals(cancelled, f.jobs.cancelOwned(1, target));
            assertEquals(1, f.jobs.listOwned(1, ALL).activeCount());
            f.jobs.submit(1, command(3));
            assertEquals(JobService.Rejection.ACTIVE_LIMIT, assertThrows(JobService.SubmissionRejected.class,
                () -> f.jobs.submit(1, command(4))).reason());
            f.release.countDown();
            List.copyOf(f.handles).getLast().await(WAIT);
            assertEquals(List.of(1, 3), List.copyOf(f.calls));
        }
    }

    @Test
    void observersFinishBeforeInitiatorWhileAnotherSubmissionUsesReleasedQuota() throws Exception {
        try (var f = new Fixture()) {
            f.block();
            var id = f.jobs.submit(1, command(2));
            var removed = new CountDownLatch(1);
            var observed = new CountDownLatch(4);
            var answer = new AtomicReference<Cancellation>();
            var pages = race(5, WAIT, i -> {
                if (i == 0) {
                    try {
                        answer.set(f.registry.cancelOwned(1, id, handle -> {
                            var result = f.pool.tryCancelQueued(handle);
                            assertEquals(QueuedCancellation.CANCELLED, result);
                            assertEquals(PUBLIC_REMOVAL, handle.cancellationOrigin());
                            removed.countDown();
                            await(observed);
                            f.ticks.incrementAndGet();
                            return result;
                        }));
                    } finally {
                        removed.countDown();
                    }
                    return f.snapshot(1, id);
                }
                try {
                    await(removed);
                    if (i == 1) {
                        f.jobs.submit(1, command(3));
                    }
                    if (i % 2 == 0) {
                        var page = f.jobs.listOwned(1, new JobListQuery(0, 1, CANCELLED));
                        assertEquals(1, page.totalElements());
                        assertTrue(page.activeCount() == 1 || page.activeCount() == 2);
                        return page.jobs().getFirst();
                    }
                    return f.snapshot(1, id);
                } finally {
                    observed.countDown();
                }
            });
            assertEquals(CANCELLED, pages.getFirst().status());
            assertEquals(1, pages.stream().distinct().count());
            assertEquals(new Cancellation.Confirmed(pages.getFirst()), answer.get());
            assertEquals(2, f.jobs.listOwned(1, ALL).activeCount());
            f.ticks.set(Duration.ofMinutes(5).toNanos());
            assertEquals(Refused.NOT_FOUND, f.jobs.cancelOwned(1, id));
            f.release.countDown();
            List.copyOf(f.handles).getLast().await(WAIT);
            assertEquals(List.of(1), List.copyOf(f.calls));
        }
    }

    @Test
    void failureReturningRemovalResultCannotContradictAnObserversConfirmation() throws Exception {
        try (var f = new Fixture()) {
            f.block();
            var id = f.jobs.submit(1, command(2));
            var observed = new AtomicReference<JobSnapshot>();
            var result = f.registry.cancelOwned(1, id, handle -> {
                assertEquals(QueuedCancellation.CANCELLED, f.pool.tryCancelQueued(handle));
                observed.set(f.snapshot(1, id));
                f.ticks.incrementAndGet();
                throw new IllegalStateException("Lost cancellation response");
            });
            assertEquals(CANCELLED, observed.get().status());
            assertEquals(new Cancellation.Confirmed(observed.get()), result);
            assertEquals(1, f.jobs.listOwned(1, ALL).activeCount());
            f.release.countDown();
            f.handles.element().await(WAIT);
            assertEquals(List.of(1), List.copyOf(f.calls));
        }
    }

    @Test
    void dispatchWinsEvenWhileRegistryStillShowsQueued() throws Exception {
        try (var f = new Fixture()) {
            f.block();
            var dequeued = new CountDownLatch(1);
            var start = new CountDownLatch(1);
            f.dispatch = task -> {
                dequeued.countDown();
                await(start);
                task.run();
            };
            var id = f.jobs.submit(1, command(2));
            try {
                assertEquals(QUEUED, f.snapshot(1, id).status());
                f.release.countDown();
                await(dequeued);
                assertEquals(QUEUED, f.snapshot(1, id).status());
                assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(1, id));
                assertEquals(1, f.jobs.listOwned(1, ALL).activeCount());
                assertFalse(f.worker.get().isInterrupted());
            } finally {
                start.countDown();
            }
            List.copyOf(f.handles).getLast().await(WAIT);
            assertEquals(SUCCEEDED, f.snapshot(1, id).status());
            assertEquals(List.of(1, 2), List.copyOf(f.calls));
        }
    }

    @Test
    void dispatchAndCompletionBetweenLookupAndRemovalAreReobserved() throws Exception {
        try (var f = new Fixture()) {
            var running = f.block();
            assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(1, running));
            assertFalse(f.worker.get().isInterrupted());
            var target = f.jobs.submit(1, command(2));
            assertEquals(Refused.NOT_CANCELLABLE, f.registry.cancelOwned(1, target, handle -> {
                f.release.countDown();
                try {
                    handle.await(WAIT);
                } catch (Exception failure) {
                    throw new AssertionError(failure);
                }
                return f.pool.tryCancelQueued(handle);
            }));
            assertEquals(SUCCEEDED, f.snapshot(1, running).status());
            assertEquals(SUCCEEDED, f.snapshot(1, target).status());
            assertEquals(List.of(1, 2), List.copyOf(f.calls));
        }
    }

    @Test
    void pendingSuccessCannotBeCancelledOrReleaseItsQuota() throws Exception {
        try (var f = new Fixture()) {
            f.dispatch = task -> {
                task.run();
                f.entered.countDown();
                await(f.release);
            };
            var id = f.jobs.submit(1, command(2));
            await(f.entered);
            assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(1, id));
            assertEquals(RUNNING, f.snapshot(1, id).status());
            assertEquals(1, f.jobs.listOwned(1, ALL).activeCount());
            f.release.countDown();
            f.handles.element().await(WAIT);
            assertEquals(SUCCEEDED, f.snapshot(1, id).status());
        }
    }

    @Test
    void waitingPastTheDispatchDeadlineDoesNotEvictOrStartQueuedWork() throws Exception {
        try (var f = new Fixture()) {
            f.block();
            var removed = f.jobs.submit(1, command(2));
            var dispatched = f.jobs.submit(2, command(3));
            f.ticks.set(LIMIT);
            assertInstanceOf(Cancellation.Confirmed.class, f.jobs.cancelOwned(1, removed));
            f.release.countDown();
            List.copyOf(f.handles).getLast().await(WAIT);
            assertEquals(CANCELLED, f.snapshot(1, removed).status());
            assertEquals(JobSnapshot.FailureCode.QUEUE_TIMEOUT, f.snapshot(2, dispatched).failureCode());
            assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(2, dispatched));
            assertEquals(List.of(1), List.copyOf(f.calls));
        }
    }
}
