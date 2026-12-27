package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import io.github.bagpiper1458.cryptoflow.job.JobCancellationConcurrencyTest.Fixture;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation.Refused;

import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.CancellationOrigin.*;
import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.QueuedCancellation;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class JobCancellationShutdownTest {

    private static final class Shutdown implements AutoCloseable {
        final FutureTask<Boolean> done;
        final Thread caller;

        Shutdown(Fixture fixture) {
            done = new FutureTask<>(() -> {
                fixture.jobs.shutdown();
                return Thread.currentThread().isInterrupted();
            });
            caller = Thread.ofPlatform().start(done);
        }

        void awaitClosing(Fixture fixture) {
            long deadline = System.nanoTime() + WAIT.toNanos();
            while (!fixture.pool.isShutdown()) {
                assertTrue(System.nanoTime() - deadline < 0);
                Thread.onSpinWait();
            }
        }

        @Override
        public void close() {
            assertAll(() -> done.get(WAIT.toNanos(), TimeUnit.NANOSECONDS),
                () -> assertTrue(caller.join(WAIT)));
        }
    }

    @Test
    void gracefulShutdownRejectsNewClaimsAndKeepsAnAlreadyRemovedSnapshot() throws Exception {
        try (var f = new Fixture()) {
            var running = f.block();
            var removed = f.jobs.submit(1, command(2));
            var waiting = f.jobs.submit(2, command(3));
            var outcome = f.registry.cancelOwned(1, removed, handle -> {
                var win = f.pool.tryCancelQueued(handle);
                assertEquals(QueuedCancellation.CANCELLED, win);
                try (var shutdown = new Shutdown(f)) {
                    try {
                        shutdown.awaitClosing(f);
                        assertEquals(Refused.UNAVAILABLE, f.jobs.cancelOwned(2, waiting));
                        assertEquals(Refused.NOT_FOUND, f.jobs.cancelOwned(1, waiting));
                        assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(1, running));
                        assertInstanceOf(Cancellation.Confirmed.class, f.jobs.cancelOwned(1, removed));
                    } finally {
                        f.release.countDown();
                    }
                }
                return win;
            });
            assertEquals(new Cancellation.Confirmed(f.snapshot(1, removed)), outcome);
            assertEquals(SUCCEEDED, f.snapshot(2, waiting).status());
            assertEquals(List.of(1, 3), List.copyOf(f.calls));
            var report = f.pool.shutdown();
            assertFalse(report.forced());
            assertTrue(report.neverStartedTasks().isEmpty());
            f.jobs.shutdown();
            assertEquals(outcome, f.jobs.cancelOwned(1, removed));
        }
    }

    @Test
    void forcedShutdownWinsTheRemainingCandidateAndNeverReclaimsPublicRemoval() throws Exception {
        try (var f = new Fixture()) {
            var interrupted = new CountDownLatch(1);
            f.verify = (cmd, start) -> {
                f.entered.countDown();
                try {
                    if (!f.release.await(WAIT.toSeconds(), TimeUnit.SECONDS)) {
                        throw new AssertionError("Missing shutdown");
                    }
                    return fail("Expected interruption");
                } catch (InterruptedException stopping) {
                    interrupted.countDown();
                    await(f.release);
                    throw stopping;
                }
            };
            var running = f.block();
            var removed = f.jobs.submit(1, command(2));
            var drained = f.jobs.submit(2, command(3));
            var handles = List.copyOf(f.handles);
            var publicOutcome = f.jobs.cancelOwned(1, removed);
            assertInstanceOf(Cancellation.Confirmed.class, publicOutcome);
            f.ticks.incrementAndGet();
            var drainOutcome = f.registry.cancelOwned(2, drained, handle -> {
                try (var shutdown = new Shutdown(f)) {
                    try {
                        shutdown.awaitClosing(f);
                        shutdown.caller.interrupt();
                        await(interrupted);
                        assertFalse(handles.getFirst().isDone());
                        assertEquals(RUNNING, f.snapshot(1, running).status());
                        assertEquals(Refused.NOT_CANCELLABLE, f.jobs.cancelOwned(1, running));
                        assertEquals(1, f.jobs.listOwned(1, JobCancellationConcurrencyTest.ALL).activeCount());
                    } finally {
                        f.release.countDown();
                    }
                }
                var result = f.pool.tryCancelQueued(handle);
                assertEquals(QueuedCancellation.SHUTDOWN, result);
                return result;
            });
            var report = f.pool.shutdown();
            assertTrue(report.forced());
            assertTrue(report.interrupted());
            assertTrue(report.terminated());
            assertEquals(List.of(handles.getLast()), report.neverStartedTasks());
            assertEquals(PUBLIC_REMOVAL, handles.get(1).cancellationOrigin());
            assertEquals(SHUTDOWN_DRAIN, handles.getLast().cancellationOrigin());
            assertEquals(List.of(1), List.copyOf(f.calls));
            assertEquals(CANCELLED, f.snapshot(1, running).status());
            assertNotNull(f.snapshot(1, running).startedAt());
            assertEquals(CANCELLED, f.snapshot(2, drained).status());
            assertNull(f.snapshot(2, drained).startedAt());
            assertEquals(new Cancellation.Confirmed(f.snapshot(2, drained)), drainOutcome);
            f.jobs.shutdown();
            f.registry.reconcile(report);
            assertEquals(publicOutcome, f.jobs.cancelOwned(1, removed));
            assertEquals(drainOutcome, f.jobs.cancelOwned(2, drained));
            f.ticks.set(Duration.ofMinutes(5).toNanos());
            assertEquals(Refused.NOT_FOUND, f.jobs.cancelOwned(1, removed));
            assertEquals(drainOutcome, f.jobs.cancelOwned(2, drained));
            f.ticks.incrementAndGet();
            assertEquals(Refused.NOT_FOUND, f.jobs.cancelOwned(2, drained));
        }
    }
}
