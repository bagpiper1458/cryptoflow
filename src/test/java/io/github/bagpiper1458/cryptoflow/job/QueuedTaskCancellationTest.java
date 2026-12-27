package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;

import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.CancellationOrigin.PUBLIC_REMOVAL;
import static io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.QueuedCancellation.*;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

public class QueuedTaskCancellationTest {

    private final BoundedJobExecutor executor = new BoundedJobExecutor(
        new JobProperties(1, 2, WAIT, Duration.ofSeconds(2)));
    private final AtomicReference<Thread> worker = new AtomicReference<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private TaskHandle blocker;

    @BeforeEach
    void blockWorker() {
        var entered = new CountDownLatch(1);
        blocker = executor.submit(() -> {
            worker.set(Thread.currentThread());
            entered.countDown();
            await(release);
        });
        await(entered);
    }

    @AfterEach
    void cleanup() {
        release.countDown();
        assertAll(() -> blocker.await(WAIT), () -> assertTrue(executor.shutdown().terminated()),
            () -> assertTrue(worker.get().join(WAIT)));
    }

    @Test
    void removesOnlyOneSubmissionOfTheSameRunnableAndRecoversCapacityImmediately() throws Exception {
        var calls = new AtomicInteger();
        Runnable repeated = calls::incrementAndGet;
        var first = executor.submit(repeated);
        var second = executor.submit(repeated);
        assertThrows(java.util.concurrent.RejectedExecutionException.class, () -> executor.submit(repeated));
        assertEquals(CANCELLED, executor.tryCancelQueued(second));
        assertEquals(PUBLIC_REMOVAL, second.cancellationOrigin());
        assertThrows(CancellationException.class, () -> second.await(Duration.ZERO));
        assertEquals(NOT_QUEUED, executor.tryCancelQueued(second));
        assertFalse(first.isDone());
        assertNull(first.cancellationOrigin());
        var replacement = executor.submit(() -> calls.addAndGet(10));
        assertFalse(blocker.isDone());
        assertEquals(0, calls.get());
        release.countDown();
        first.await(WAIT);
        replacement.await(WAIT);
        assertEquals(11, calls.get());
        assertEquals(NOT_QUEUED, executor.tryCancelQueued(first));
        assertTrue(executor.shutdown().neverStartedTasks().isEmpty());
    }

    @Test
    void rejectsForeignUnboundAndCopiedHandlesBeforeMutation() throws Exception {
        var secondPool = new BoundedJobExecutor(new JobProperties(1, 1, WAIT, Duration.ofSeconds(1)));
        var calls = new AtomicInteger();
        var target = executor.submit(calls::incrementAndGet);
        try {
            assertThrows(IllegalArgumentException.class, () -> secondPool.tryCancelQueued(target));
            assertThrows(NullPointerException.class, () -> executor.tryCancelQueued(null));
            assertThrows(IllegalArgumentException.class, () -> executor.tryCancelQueued(mock(TaskHandle.class)));
            var copy = spy(target);
            assertThrows(IllegalArgumentException.class, () -> executor.tryCancelQueued(copy));
            assertNull(target.cancellationOrigin());
            assertEquals(NOT_QUEUED, executor.tryCancelQueued(blocker));
            assertFalse(blocker.isDone());
        } finally {
            release.countDown();
            assertTrue(secondPool.shutdown().terminated());
        }
        target.await(WAIT);
        assertEquals(1, calls.get());
    }

    // The worker is gated. Replace the queued Future with a spy before binding,
    // preserving the handle/back-reference pair and the real pool.remove operation.
    private static TaskHandle instrument(BoundedJobExecutor executor, Runnable task, String fault) {
        TaskHandle handle = executor.submit(task);
        var pool = (ThreadPoolExecutor) ReflectionTestUtils.getField(executor, "pool");
        var original = (FutureTask<?>) ReflectionTestUtils.getField(handle, "result");
        assertTrue(pool.remove(original));
        var submission = spy(original);
        ReflectionTestUtils.setField(handle, "result", submission);
        doAnswer(call -> {
            assertFalse(pool.getQueue().contains(submission));
            assertEquals(PUBLIC_REMOVAL, handle.cancellationOrigin());
            assertFalse(handle.isDone());
            if (fault.equals("false")) {
                return false;
            }
            if (fault.equals("after")) {
                call.callRealMethod();
            }
            throw new IllegalStateException("Test completion fault");
        }).when(submission).cancel(false);
        pool.execute(submission);
        return handle;
    }

    /** Test-only service for the HTTP suite. Use one clock for dispatch, processing and expiry. */
    public static JobService controlledService(BoundedJobExecutor executor, AtomicLong ticks, AtomicBoolean failNext) {
        return new JobService(executor, new JobRegistry(Clock.systemUTC(), ticks::get),
            new MatrixJobProcessor(ticks::get)::verify, task -> failNext.getAndSet(false)
                ? instrument(executor, task, "false") : executor.submit(task));
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "before", "after"})
    void resolvesRemovedFutureEvenWhenCancelFailsOrThrows(String fault) throws Exception {
        var registry = new JobRegistry(Clock.systemUTC(), System::nanoTime);
        var calls = new AtomicInteger();
        var handle = new AtomicReference<TaskHandle>();
        var jobs = new JobService(executor, registry, (cmd, start) -> {
            calls.incrementAndGet();
            return fail("Removed task ran");
        }, task -> {
            handle.set(instrument(executor, task, fault));
            return handle.get();
        });
        var id = jobs.submit(1, command(1));
        var outcome = jobs.cancelOwned(1, id);
        var snapshot = jobs.findOwned(1, id).orElseThrow();
        assertTrue(handle.get().isDone());
        if (fault.equals("after")) {
            assertEquals(new JobService.Cancellation.Confirmed(snapshot), outcome);
            assertEquals(JobStatus.CANCELLED, snapshot.status());
            assertThrows(CancellationException.class, () -> handle.get().await(Duration.ZERO));
        } else {
            assertEquals(JobService.Cancellation.Refused.OPERATION_FAILED, outcome);
            assertEquals(JobStatus.FAILED, snapshot.status());
            assertEquals(JobSnapshot.FailureCode.EXECUTION_FAILED, snapshot.failureCode());
            assertThrows(ExecutionException.class, () -> handle.get().await(Duration.ZERO));
        }
        assertEquals(0, jobs.listOwned(1, new JobListQuery(0, 1, null)).activeCount());
        assertEquals(List.of(snapshot), registry.snapshotsOwned(1));
        release.countDown();
        assertTrue(executor.shutdown().terminated());
        assertEquals(0, calls.get());
    }
}
