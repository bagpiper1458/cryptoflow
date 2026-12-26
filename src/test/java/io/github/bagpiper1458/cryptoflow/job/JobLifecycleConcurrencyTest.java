package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.context.request.RequestContextHolder;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.PreparedMatrix;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.STANDARD_1;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.CIRCULANT;
import static org.junit.jupiter.api.Assertions.*;

public class JobLifecycleConcurrencyTest {

    static final Duration WAIT = Duration.ofSeconds(15);
    static final long LIMIT = Duration.ofSeconds(30).toNanos();

    static MatrixJobCommand command(int marker) {
        return new MatrixJobCommand(CIRCULANT, 64, marker, STANDARD_1);
    }

    static void await(CountDownLatch gate) {
        try {
            assertTrue(gate.await(WAIT.toNanos(), TimeUnit.NANOSECONDS), "Test gate timed out");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    @FunctionalInterface
    public interface Caller<T> {
        T call(int index) throws Exception;
    }

    // Shared by the service, MockMvc and loopback HTTP batches. Every caller has a barrier slot.
    public static <T> List<T> race(int count, Duration budget, Caller<T> caller) throws Exception {
        assertTrue(count > 0 && count <= 8);
        var barrier = new CyclicBarrier(count);
        var pool = new ThreadPoolExecutor(count, count, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(count));
        var futures = new ArrayList<Future<T>>();
        long deadline = System.nanoTime() + budget.toNanos();
        try (AutoCloseable cleanup = () -> {
            futures.forEach(future -> future.cancel(true));
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }) {
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(pool.submit(() -> {
                    barrier.await(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                    return caller.call(index);
                }));
            }
            var results = new ArrayList<T>();
            assertAll(futures.stream().map(f -> (Executable) () ->
                results.add(f.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS))));
            return results;
        }
    }

    static void assertIsolated() {
        assertTrue(SecurityContextHolder.getContext().getAuthentication() == null, "Unexpected authentication");
        assertTrue(RequestContextHolder.getRequestAttributes() == null, "Unexpected request context");
    }

    // Own the pool and observe the actual runnable, including pre-dispatch expiry and post-outcome work.
    static final class Harness implements AutoCloseable {
        final AtomicLong ticks = new AtomicLong();
        final JobRegistry registry = new JobRegistry(Clock.systemUTC(), ticks::get);
        final MatrixJobProcessor processor = new MatrixJobProcessor(ticks::get);
        final Set<Thread> workers = ConcurrentHashMap.newKeySet();
        final ConcurrentLinkedQueue<TaskHandle> handles = new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<Integer> invocations = new ConcurrentLinkedQueue<>();
        final BoundedJobExecutor pool;
        final JobService jobs;
        JobService.Verification verify = processor::verify;
        Consumer<Runnable> dispatch = Runnable::run;

        Harness(int workers, int queue) {
            pool = new BoundedJobExecutor(new JobProperties(workers, queue, WAIT, Duration.ofSeconds(5)));
            jobs = new JobService(pool, registry, (cmd, start) -> {
                invocations.add(cmd.vectorCount());
                return verify.verify(cmd, start);
            }, task -> {
                var handle = pool.submit(() -> {
                    this.workers.add(Thread.currentThread());
                    assertIsolated();
                    try {
                        dispatch.accept(task);
                    } finally {
                        assertIsolated();
                    }
                });
                handles.add(handle);
                return handle;
            });
        }

        void finish() {
            long deadline = System.nanoTime() + WAIT.toNanos();
            assertAll(handles.stream().map(handle -> (Executable) () ->
                handle.await(Duration.ofNanos(Math.max(0, deadline - System.nanoTime())))));
        }

        JobSnapshot snapshot(long owner, UUID id) {
            return jobs.findOwned(owner, id).orElseThrow();
        }

        @Override
        public void close() {
            jobs.shutdown();
            assertAll(
                () -> assertTrue(pool.isTerminated()),
                () -> assertAll(workers.stream().map(thread -> (Executable) () ->
                    assertTrue(thread.join(Duration.ofSeconds(5))))),
                () -> assertAll(handles.stream().map(handle -> (Executable) () -> {
                    try {
                        handle.await(Duration.ZERO);
                    } catch (java.util.concurrent.CancellationException cancelled) {
                        assertTrue(pool.shutdown().neverStartedTasks().contains(handle));
                    }
                }))
            );
        }
    }

    @Test
    void shouldPreserveLegalStatesDuringConcurrentOwnerPolling() throws Exception {
        try (var h = new Harness(1, 1)) {
            var start = new CountDownLatch(1);
            var entered = new CountDownLatch(1);
            var compute = new CountDownLatch(1);
            var pending = new CountDownLatch(1);
            var finish = new CountDownLatch(1);
            h.dispatch = task -> {
                await(start);
                task.run();
                pending.countDown();
                await(finish);
            };
            h.verify = (cmd, tick) -> {
                entered.countDown();
                await(compute);
                return h.processor.verify(cmd, tick);
            };
            try {
                UUID id = h.jobs.submit(1, command(1));
                observe(h, id, QUEUED);
                start.countDown();
                await(entered);
                observe(h, id, RUNNING);
                compute.countDown();
                await(pending);
                observe(h, id, RUNNING);
                UUID second = h.jobs.submit(1, command(2));
                assertEquals(JobService.Rejection.ACTIVE_LIMIT, assertThrows(JobService.SubmissionRejected.class,
                    () -> h.jobs.submit(1, command(3))).reason());
                finish.countDown();
                h.finish();
                observe(h, id, SUCCEEDED);
                observe(h, id, SUCCEEDED);
                assertEquals(SUCCEEDED, h.snapshot(1, second).status());
                assertEquals(List.of(1, 2), List.copyOf(h.invocations));
            } finally {
                start.countDown();
                compute.countDown();
                finish.countDown();
            }
        }
    }

    private static void observe(Harness h, UUID id, JobStatus state) throws Exception {
        race(6, WAIT, index -> {
            assertTrue(h.jobs.findOwned(2, id).isEmpty());
            if (index % 2 == 0) {
                var snapshot = h.snapshot(1, id);
                assertEquals(id, snapshot.jobId());
                assertEquals(state, snapshot.status());
                assertEquals(state == SUCCEEDED, snapshot.result() != null);
                assertNull(snapshot.failureCode());
            }
            return index;
        });
    }

    @Test
    void shouldExpireQueuedJobAtDispatchAndRecoverCapacity() throws Exception {
        for (long elapsed : List.of(LIMIT - 1, LIMIT, LIMIT + 1)) {
            try (var h = new Harness(1, 2)) {
                var occupied = new CountDownLatch(1);
                var release = new CountDownLatch(1);
                try {
                    h.handles.add(h.pool.submit(() -> {
                        h.workers.add(Thread.currentThread());
                        occupied.countDown();
                        await(release);
                    }));
                    await(occupied);
                    UUID id = h.jobs.submit(1, command(4));
                    h.ticks.set(elapsed);
                    assertEquals(QUEUED, h.snapshot(1, id).status());
                    release.countDown();
                    h.finish();
                    var snapshot = h.snapshot(1, id);
                    if (elapsed < LIMIT) {
                        assertEquals(SUCCEEDED, snapshot.status());
                        assertEquals(List.of(4), List.copyOf(h.invocations));
                    } else {
                        assertEquals(FAILED, snapshot.status());
                        assertEquals(FailureCode.QUEUE_TIMEOUT, snapshot.failureCode());
                        assertNull(snapshot.startedAt());
                        assertTrue(h.invocations.isEmpty());
                    }
                    UUID next = h.jobs.submit(1, command(5));
                    h.finish();
                    assertEquals(SUCCEEDED, h.snapshot(1, next).status());
                } finally {
                    release.countDown();
                }
            }
        }
    }

    @Test
    void shouldRecoverAfterCooperativeProcessorDeadline() {
        try (var h = new Harness(1, 2)) {
            var calculations = new AtomicInteger();
            MatrixMultiplier measured = new MatrixMultiplier() {
                public PreparedMatrix prepareToeplitz(int[] column, int[] row) {
                    throw new AssertionError("Expected a circulant job");
                }

                public PreparedMatrix prepareCirculant(int[] column) {
                    var actual = new NaiveMatrixMultiplier().prepareCirculant(column);
                    return new PreparedMatrix() {
                        public int size() { return actual.size(); }

                        public int[] multiply(int[] vector) {
                            int[] result = actual.multiply(vector);
                            if (calculations.incrementAndGet() == 2) {
                                h.ticks.set(LIMIT);
                            }
                            return result;
                        }
                    };
                }
            };
            h.verify = new MatrixJobProcessor(measured, new DynamicMatrixMultiplier(), h.ticks::get)::verify;
            UUID id = h.jobs.submit(1, command(6));
            h.finish();
            var failed = h.snapshot(1, id);
            assertEquals(2, calculations.get());
            assertEquals(FAILED, failed.status());
            assertEquals(FailureCode.EXECUTION_TIMEOUT, failed.failureCode());
            assertNull(failed.result());
            UUID recovery = h.jobs.submit(1, command(7));
            h.finish();
            assertEquals(new MatrixJobResult(CIRCULANT, 64, 7, true), h.snapshot(1, recovery).result());
            assertEquals(9, calculations.get());
            assertEquals(1, h.workers.size());
        }
    }

    @Test
    void shouldReuseWorkerWithoutResidualAuthenticationOrJobContext() {
        try (var h = new Harness(1, 2)) {
            h.verify = (cmd, tick) -> {
                if (cmd.vectorCount() == 2) {
                    throw new IllegalStateException("Controlled verification failure");
                }
                return h.processor.verify(cmd, tick);
            };
            int marker = 0;
            for (long owner : List.of(1L, 2L, 3L, 1L)) {
                UUID id = h.jobs.submit(owner, command(++marker));
                h.finish();
                assertTrue(h.jobs.findOwned(owner % 3 + 1, id).isEmpty());
                var snapshot = h.snapshot(owner, id);
                if (marker == 2) {
                    assertEquals(FAILED, snapshot.status());
                    assertEquals(FailureCode.EXECUTION_FAILED, snapshot.failureCode());
                    assertNull(snapshot.result());
                } else {
                    assertEquals(SUCCEEDED, snapshot.status());
                    assertEquals(new MatrixJobResult(CIRCULANT, 64, marker, true), snapshot.result());
                }
            }
            assertEquals(List.of(1, 2, 3, 4), List.copyOf(h.invocations));
            assertEquals(1, h.workers.size());
        }
    }
}
