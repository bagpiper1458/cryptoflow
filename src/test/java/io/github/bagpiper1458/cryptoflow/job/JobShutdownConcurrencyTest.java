package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class JobShutdownConcurrencyTest {

    private record Accepted(long owner, UUID id, BoundedJobExecutor.TaskHandle handle) {}

    private static List<Accepted> fill(Harness h, CountDownLatch running) {
        var jobs = new ArrayList<Accepted>();
        for (int i = 1; i <= 6; i++) {
            long owner = i;
            UUID id = h.jobs.submit(owner, command(i));
            jobs.add(new Accepted(owner, id, List.copyOf(h.handles).getLast()));
            if (i == 2) {
                await(running);
            }
        }
        for (int i = 0; i < jobs.size(); i++) {
            var job = jobs.get(i);
            assertEquals(i < 2 ? RUNNING : QUEUED, h.snapshot(job.owner(), job.id()).status());
        }
        return jobs;
    }

    private static final class Shutdown implements AutoCloseable {
        private final FutureTask<Boolean> completion;
        private final Thread owner;

        Shutdown(Harness h) {
            completion = new FutureTask<>(() -> {
                h.jobs.shutdown();
                return Thread.currentThread().isInterrupted();
            });
            owner = Thread.ofPlatform().name("test-job-shutdown-owner").start(completion);
        }

        void verifyClosedAdmission(Harness h, List<Accepted> jobs) throws Exception {
            long deadline = System.nanoTime() + WAIT.toNanos();
            while (!h.pool.isShutdown()) {
                assertTrue(System.nanoTime() - deadline < 0, "Shutdown did not begin");
                Thread.onSpinWait();
            }
            race(4, WAIT, index -> {
                var accepted = jobs.get(index);
                assertEquals(index < 2 ? RUNNING : QUEUED, h.snapshot(accepted.owner(), accepted.id()).status());
                assertEquals(JobService.Rejection.SHUTDOWN, assertThrows(JobService.SubmissionRejected.class,
                    () -> h.jobs.submit(20 + index, command(20 + index))).reason());
                return index;
            });
            assertFalse(completion.isDone());
        }

        @Override
        public void close() {
            assertAll(
                () -> completion.get(WAIT.toSeconds(), TimeUnit.SECONDS),
                () -> assertTrue(owner.join(WAIT))
            );
        }
    }

    @Test
    void shouldDrainAcceptedJobsAndRejectNewSubmissionsDuringGracefulShutdown() throws Exception {
        try (var h = new Harness(2, 4)) {
            var running = new CountDownLatch(2);
            var release = new CountDownLatch(1);
            h.verify = (cmd, tick) -> {
                running.countDown();
                await(release);
                return h.processor.verify(cmd, tick);
            };
            try {
                var accepted = fill(h, running);
                try (var shutdown = new Shutdown(h)) {
                    try {
                        shutdown.verifyClosedAdmission(h, accepted);
                    } finally {
                        release.countDown();
                    }
                    assertFalse(shutdown.completion.get(WAIT.toSeconds(), TimeUnit.SECONDS));
                }
                var report = h.pool.shutdown();
                assertFalse(report.forced());
                assertFalse(report.interrupted());
                assertTrue(report.terminated());
                assertTrue(report.neverStartedTasks().isEmpty());
                h.finish();
                assertEquals(2, h.workers.size());
                assertEquals(List.of(1, 2, 3, 4, 5, 6), h.invocations.stream().sorted().toList());
                var results = accepted.stream().map(job -> h.snapshot(job.owner(), job.id())).toList();
                for (int i = 0; i < results.size(); i++) {
                    assertEquals(SUCCEEDED, results.get(i).status());
                    assertEquals(i + 1, results.get(i).result().vectorsVerified());
                }
                h.jobs.shutdown();
                assertSame(report, h.pool.shutdown());
                assertEquals(results, accepted.stream().map(job -> h.snapshot(job.owner(), job.id())).toList());
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void shouldReconcileRunningAndNeverStartedJobsDuringForcedShutdown() throws Exception {
        try (var h = new Harness(2, 4)) {
            UUID completed = h.jobs.submit(10, command(10));
            h.finish();
            var baseline = h.snapshot(10, completed);
            assertEquals(SUCCEEDED, baseline.status());
            var running = new CountDownLatch(2);
            var interruptible = new CountDownLatch(1);
            var interrupted = new CountDownLatch(2);
            var exit = new CountDownLatch(1);
            h.verify = (cmd, tick) -> {
                running.countDown();
                try {
                    assertTrue(interruptible.await(WAIT.toSeconds(), TimeUnit.SECONDS));
                } catch (InterruptedException stopping) {
                    interrupted.countDown();
                    await(exit);
                    throw stopping;
                }
                return h.processor.verify(cmd, tick);
            };
            try {
                var accepted = fill(h, running);
                try (var shutdown = new Shutdown(h)) {
                    try {
                        shutdown.verifyClosedAdmission(h, accepted);
                        shutdown.owner.interrupt();
                        await(interrupted);
                        for (var job : accepted.subList(0, 2)) {
                            assertFalse(job.handle().isDone());
                            assertEquals(RUNNING, h.snapshot(job.owner(), job.id()).status());
                        }
                    } finally {
                        interruptible.countDown();
                        exit.countDown();
                    }
                    assertTrue(shutdown.completion.get(WAIT.toSeconds(), TimeUnit.SECONDS));
                }
                var report = h.pool.shutdown();
                assertTrue(report.forced());
                assertTrue(report.interrupted());
                assertTrue(report.terminated());
                assertEquals(accepted.subList(2, 6).stream().map(Accepted::handle).toList(),
                    report.neverStartedTasks());
                for (var handle : report.neverStartedTasks()) {
                    assertThrows(CancellationException.class, () -> handle.await(Duration.ZERO));
                }
                assertEquals(List.of(1, 2, 10), h.invocations.stream().sorted().toList());
                assertEquals(2, h.workers.size());
                assertEquals(baseline, h.snapshot(10, completed));
                var results = accepted.stream().map(job -> h.snapshot(job.owner(), job.id())).toList();
                for (int i = 0; i < results.size(); i++) {
                    var result = results.get(i);
                    assertEquals(CANCELLED, result.status());
                    assertEquals(i < 2, result.startedAt() != null);
                    assertNull(result.failureCode());
                    assertNull(result.result());
                }
                h.jobs.shutdown();
                assertSame(report, h.pool.shutdown());
                assertEquals(results, accepted.stream().map(job -> h.snapshot(job.owner(), job.id())).toList());
                h.ticks.set(Duration.ofMinutes(5).toNanos());
                h.jobs.shutdown();
                accepted.forEach(job -> assertTrue(h.jobs.findOwned(job.owner(), job.id()).isEmpty()));
            } finally {
                interruptible.countDown();
                exit.countDown();
            }
        }
    }
}
