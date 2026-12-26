package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.ShutdownReport;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;

import static org.junit.jupiter.api.Assertions.*;

class BoundedJobExecutorTest {

    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final Duration GRACE = Duration.ofSeconds(5);
    private static final Duration FINAL_WAIT = Duration.ofSeconds(2);
    private static final Duration SHORT = Duration.ofMillis(10);

    private final List<Thread> callers = new ArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private BoundedJobExecutor executor;

    private void create(int workers, int capacity, Duration grace, Duration finalWait) {
        executor = new BoundedJobExecutor(new JobProperties(workers, capacity, grace, finalWait));
    }

    private void createSingleWorker() {
        create(1, 2, GRACE, FINAL_WAIT);
    }

    private <T> FutureTask<T> callAsync(Callable<T> action) {
        FutureTask<T> result = new FutureTask<>(action);
        callers.add(Thread.ofPlatform().start(result));
        return result;
    }

    private static long deadline() {
        return System.nanoTime() + WAIT.toNanos();
    }

    private static <T> T get(FutureTask<T> result, long deadline) throws Exception {
        return result.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
    }

    private static void awaitCondition(BooleanSupplier condition) {
        long deadline = deadline();
        while (!condition.getAsBoolean()) {
            if (deadline - System.nanoTime() <= 0) {
                fail("Condition not met within the test deadline");
            }
            Thread.yield();
        }
    }

    private static void awaitGate(CountDownLatch gate) {
        try {
            assertTrue(gate.await(15, TimeUnit.SECONDS), "Gate was not released");
        } catch (InterruptedException unexpected) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Unexpected interruption", unexpected);
        }
    }

    private TaskHandle startBlockedTask() {
        CountDownLatch started = new CountDownLatch(1);
        TaskHandle handle = executor.submit(() -> {
            started.countDown();
            awaitGate(release);
        });
        awaitGate(started);
        return handle;
    }

    private TaskHandle startInterruptibleTask() {
        CountDownLatch started = new CountDownLatch(1);
        TaskHandle handle = executor.submit(() -> {
            started.countDown();
            try {
                release.await(15, TimeUnit.SECONDS);
                fail("Expected the worker to receive an interrupt");
            } catch (InterruptedException expected) {
                Thread.currentThread().interrupt();
            }
        });
        awaitGate(started);
        return handle;
    }

    @AfterEach
    void cleanUp() throws Exception {
        release.countDown();
        try {
            if (executor != null) {
                executor.shutdown();
                awaitCondition(executor::isTerminated);
            }
        } finally {
            long deadline = deadline();
            assertAll(callers.stream().map(thread -> () -> {
                if (thread.isAlive()) {
                    long remaining = Math.max(1, deadline - System.nanoTime());
                    assertTrue(thread.join(Duration.ofNanos(remaining)));
                }
            }));
        }
    }

    @Test
    void shouldRunOnceOnDedicatedNonDaemonPlatformThread() throws Exception {
        createSingleWorker();
        AtomicInteger executions = new AtomicInteger();
        AtomicReference<Thread> worker = new AtomicReference<>();
        TaskHandle handle = executor.submit(() -> {
            worker.set(Thread.currentThread());
            executions.incrementAndGet();
        });
        handle.await(WAIT);
        assertTrue(handle.isDone());
        assertEquals(1, executions.get());
        assertNotSame(Thread.currentThread(), worker.get());
        assertTrue(worker.get().getName().matches("cryptoflow-job-worker-[0-9]+"));
        assertFalse(worker.get().isVirtual());
        assertFalse(worker.get().isDaemon());
    }

    @Test
    void shouldNotInheritSubmittingThreadStateOrAuthentication() throws Exception {
        InheritableThreadLocal<Object> local = new InheritableThreadLocal<>();
        Object marker = new Object();
        var previous = SecurityContextHolder.getContext();
        var caller = SecurityContextHolder.createEmptyContext();
        caller.setAuthentication(new TestingAuthenticationToken("test-user", null, "ROLE_USER"));
        try {
            local.set(marker);
            SecurityContextHolder.setContext(caller);
            createSingleWorker();
            executor.submit(() -> {
                try {
                    assertNull(local.get());
                    assertNull(SecurityContextHolder.getContext().getAuthentication());
                } finally {
                    local.remove();
                    SecurityContextHolder.clearContext();
                }
            }).await(WAIT);
            assertSame(marker, local.get());
            assertSame(caller, SecurityContextHolder.getContext());
        } finally {
            local.remove();
            SecurityContextHolder.setContext(previous);
        }
    }

    @Test
    void shouldReturnBeforeTaskCompletes() throws Exception {
        createSingleWorker();
        CountDownLatch started = new CountDownLatch(1);
        FutureTask<TaskHandle> submission = callAsync(() -> executor.submit(() -> {
            started.countDown();
            awaitGate(release);
        }));
        awaitGate(started);
        TaskHandle handle = get(submission, deadline());
        assertFalse(handle.isDone());
        release.countDown();
        handle.await(WAIT);
    }

    @Test
    void shouldBoundWorkersAndQueueAndRejectWithoutCallerExecution() throws Exception {
        create(3, 2, GRACE, FINAL_WAIT);
        CountDownLatch started = new CountDownLatch(3);
        AtomicInteger active = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean rejectedRan = new AtomicBoolean();
        List<TaskHandle> accepted = new ArrayList<>();
        Runnable task = () -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                calls.incrementAndGet();
                started.countDown();
                awaitGate(release);
            } finally {
                active.decrementAndGet();
            }
        };
        for (int i = 0; i < 3; i++) {
            accepted.add(executor.submit(task));
        }
        awaitGate(started);
        assertEquals(3, active.get());
        accepted.add(executor.submit(task));
        accepted.add(executor.submit(task));
        assertEquals(3, calls.get());
        assertEquals(5, new HashSet<>(accepted).size());

        Runnable rejected = new Runnable() {
            @Override
            public void run() {
                rejectedRan.set(true);
            }

            @Override
            public String toString() {
                throw new AssertionError("Rejection must not format the original task");
            }
        };
        assertThrows(RejectedExecutionException.class, () -> executor.submit(rejected));
        assertFalse(rejectedRan.get());
        release.countDown();
        long deadline = deadline();
        assertAll(accepted.stream().map(handle -> () ->
            handle.await(Duration.ofNanos(Math.max(0, deadline - System.nanoTime())))));
        assertEquals(5, calls.get());
        assertEquals(3, peak.get());
        assertEquals(0, active.get());
        executor.submit(calls::incrementAndGet).await(WAIT);
        assertEquals(6, calls.get());
        assertFalse(rejectedRan.get());
    }

    @Test
    void shouldRejectNullTasks() {
        createSingleWorker();
        assertThrows(NullPointerException.class, () -> executor.submit(null));
    }

    @Test
    void shouldExposeTheOriginalFailureAndContinueOnTheSameWorker() throws Exception {
        createSingleWorker();
        IllegalStateException fault = new IllegalStateException("Controlled test failure");
        AtomicReference<Thread> worker = new AtomicReference<>();
        TaskHandle failed = executor.submit(() -> {
            worker.set(Thread.currentThread());
            throw fault;
        });
        var observed = assertThrows(ExecutionException.class, () -> failed.await(WAIT));
        assertSame(fault, observed.getCause());
        assertTrue(failed.isDone());
        executor.submit(() -> assertSame(worker.get(), Thread.currentThread())).await(WAIT);
    }

    @Test
    void shouldValidateWaitDurationsAndAllowImmediatePolling() throws Exception {
        createSingleWorker();
        TaskHandle handle = startBlockedTask();
        assertThrows(NullPointerException.class, () -> handle.await(null));
        assertThrows(IllegalArgumentException.class, () -> handle.await(Duration.ofNanos(-1)));
        assertThrows(IllegalArgumentException.class,
            () -> handle.await(Duration.ofSeconds(Long.MAX_VALUE)));
        assertThrows(TimeoutException.class, () -> handle.await(Duration.ZERO));
        assertFalse(handle.isDone());
        release.countDown();
        handle.await(WAIT);
        handle.await(Duration.ofNanos(Long.MAX_VALUE));
        handle.await(Duration.ZERO);
    }

    @Test
    void shouldNotCancelTheTaskWhenAwaitTimesOut() throws Exception {
        createSingleWorker();
        TaskHandle handle = startBlockedTask();
        assertThrows(TimeoutException.class, () -> handle.await(SHORT));
        assertFalse(handle.isDone());
        release.countDown();
        handle.await(WAIT);
        assertTrue(handle.isDone());
    }

    @Test
    void shouldNotCancelTheTaskWhenTheWaiterIsInterrupted() throws Exception {
        createSingleWorker();
        TaskHandle handle = startBlockedTask();
        CountDownLatch entering = new CountDownLatch(1);
        FutureTask<Void> waiter = callAsync(() -> {
            entering.countDown();
            assertThrows(InterruptedException.class, () -> handle.await(WAIT));
            return null;
        });
        awaitGate(entering);
        callers.getFirst().interrupt();
        get(waiter, deadline());
        assertFalse(handle.isDone());
        release.countDown();
        handle.await(WAIT);
        assertTrue(handle.isDone());
    }

    @Test
    void shouldShutdownAnUnusedExecutorIdempotently() throws Exception {
        createSingleWorker();
        ShutdownReport report = executor.shutdown();
        assertEquals(new ShutdownReport(false, true, false, List.of()), report);
        assertTrue(executor.isShutdown());
        assertTrue(executor.isTerminated());
        assertSame(report, executor.shutdown());
        assertThrows(RejectedExecutionException.class, () -> executor.submit(() -> {}));
    }

    @Test
    void shouldFinishAcceptedTasksAndRejectNewWorkDuringGracefulShutdown() throws Exception {
        createSingleWorker();
        TaskHandle running = startBlockedTask();
        AtomicBoolean ran = new AtomicBoolean();
        TaskHandle queued = executor.submit(() -> ran.set(true));
        FutureTask<ShutdownReport> owner = callAsync(executor::shutdown);
        awaitCondition(executor::isShutdown);
        assertFalse(executor.isTerminated());
        assertThrows(RejectedExecutionException.class, () -> executor.submit(() -> {}));
        release.countDown();
        ShutdownReport report = get(owner, deadline());
        assertEquals(new ShutdownReport(false, true, false, List.of()), report);
        running.await(Duration.ZERO);
        queued.await(Duration.ZERO);
        assertTrue(ran.get());
        assertTrue(executor.isTerminated());
    }

    @Test
    void shouldInterruptRunningWorkAndReconcileOnlyDrainedIdentitiesOnce() throws Exception {
        create(1, 2, SHORT, FINAL_WAIT);
        TaskHandle finished = executor.submit(() -> {});
        finished.await(WAIT);
        TaskHandle running = startInterruptibleTask();
        AtomicInteger calls = new AtomicInteger();
        Runnable repeated = calls::incrementAndGet;
        TaskHandle first = executor.submit(repeated);
        TaskHandle second = executor.submit(repeated);
        assertNotSame(first, second);

        ShutdownReport report = executor.shutdown();
        assertTrue(report.forced());
        assertTrue(report.terminated());
        assertFalse(report.interrupted());
        running.await(Duration.ZERO);
        assertEquals(List.of(first, second), report.neverStartedTasks());
        assertThrows(UnsupportedOperationException.class, () -> report.neverStartedTasks().clear());
        assertSame(report, executor.shutdown());
        for (TaskHandle drained : report.neverStartedTasks()) {
            assertTrue(drained.isDone());
            assertThrows(CancellationException.class, () -> drained.await(Duration.ZERO));
        }
        assertEquals(0, calls.get());
    }

    @Test
    void shouldDistinguishAnObserverTimeoutFromTheSharedFinalReport() throws Exception {
        createSingleWorker();
        TaskHandle running = startBlockedTask();
        FutureTask<ShutdownReport> owner = callAsync(executor::shutdown);
        awaitCondition(executor::isShutdown);
        assertThrows(TimeoutException.class, () -> executor.awaitShutdown(SHORT));
        assertFalse(owner.isDone());
        assertFalse(running.isDone());
        release.countDown();
        ShutdownReport report = get(owner, deadline());
        assertTrue(report.terminated());
        assertFalse(report.forced());
        assertSame(report, executor.awaitShutdown(Duration.ZERO));
        assertSame(report, executor.shutdown());
    }

    @Test
    void shouldPreserveAnInterruptedObserversFlagWithoutAffectingTheOwner() throws Exception {
        createSingleWorker();
        TaskHandle running = startBlockedTask();
        FutureTask<ShutdownReport> owner = callAsync(executor::shutdown);
        awaitCondition(executor::isShutdown);
        CountDownLatch entering = new CountDownLatch(1);
        FutureTask<Boolean> observer = callAsync(() -> {
            entering.countDown();
            assertThrows(InterruptedException.class, executor::shutdown);
            return Thread.currentThread().isInterrupted();
        });
        awaitGate(entering);
        callers.getLast().interrupt();
        assertTrue(get(observer, deadline()));
        assertFalse(owner.isDone());
        release.countDown();
        ShutdownReport report = get(owner, deadline());
        assertEquals(new ShutdownReport(false, true, false, List.of()), report);
        assertSame(report, executor.shutdown());
        running.await(Duration.ZERO);
    }

    @Test
    void shouldForceShutdownOnOwnerInterruptionAndRestoreTheFlag() throws Exception {
        createSingleWorker();
        TaskHandle running = startInterruptibleTask();
        TaskHandle queued = executor.submit(() -> fail("Drained task started"));
        FutureTask<ShutdownReport> owner = callAsync(() -> {
            ShutdownReport report = executor.shutdown();
            assertTrue(Thread.currentThread().isInterrupted());
            return report;
        });
        awaitCondition(executor::isShutdown);
        callers.getFirst().interrupt();
        ShutdownReport report = get(owner, deadline());
        assertTrue(report.interrupted());
        assertTrue(report.forced());
        assertTrue(report.terminated());
        assertEquals(List.of(queued), report.neverStartedTasks());
        assertThrows(CancellationException.class, () -> queued.await(WAIT));
        assertSame(report, executor.shutdown());
        running.await(Duration.ZERO);
    }

    @Test
    void shouldReportIncompleteTerminationUntilTheWorkerActuallyExits() throws Exception {
        create(1, 1, SHORT, SHORT);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        TaskHandle running = executor.submit(() -> {
            started.countDown();
            try {
                release.await(15, TimeUnit.SECONDS);
                fail("Expected shutdown to request interruption");
            } catch (InterruptedException expected) {
                interrupted.countDown();
                // Simulate bounded cleanup that outlasts the final termination wait.
                awaitGate(release);
            }
        });
        awaitGate(started);
        ShutdownReport report;
        try {
            report = get(callAsync(executor::shutdown), deadline());
            awaitGate(interrupted);
            assertTrue(report.forced());
            assertFalse(report.terminated());
            assertFalse(executor.isTerminated());
            assertFalse(running.isDone());
            assertTrue(report.neverStartedTasks().isEmpty());
        } finally {
            release.countDown();
        }
        running.await(WAIT);
        awaitCondition(executor::isTerminated);
        assertSame(report, executor.shutdown());
        assertFalse(report.terminated());
    }

    @Test
    void shouldShareOneReconciliationAcrossConcurrentShutdownCallers() throws Exception {
        createSingleWorker();
        TaskHandle running = startInterruptibleTask();
        TaskHandle drained = executor.submit(() -> fail("Drained task started"));
        FutureTask<ShutdownReport> owner = callAsync(executor::shutdown);
        awaitCondition(executor::isShutdown);
        List<FutureTask<ShutdownReport>> observers = new ArrayList<>();
        CountDownLatch ready = new CountDownLatch(3);
        for (int i = 0; i < 3; i++) {
            observers.add(callAsync(() -> {
                ready.countDown();
                return executor.shutdown();
            }));
        }
        awaitGate(ready);
        callers.getFirst().interrupt();
        long deadline = deadline();
        ShutdownReport report = get(owner, deadline);
        assertAll(observers.stream().map(observer ->
            () -> assertSame(report, get(observer, deadline))));
        assertEquals(List.of(drained), report.neverStartedTasks());
        assertTrue(report.interrupted());
        assertTrue(report.terminated());
        assertThrows(CancellationException.class, () -> drained.await(Duration.ZERO));
        running.await(Duration.ZERO);
    }

    @Test
    void shouldAccountForEverySubmissionRacingShutdown() throws Exception {
        create(2, 4, GRACE, FINAL_WAIT);
        int submitters = 6;
        CyclicBarrier race = new CyclicBarrier(submitters + 1);
        List<AtomicInteger> executions = new ArrayList<>();
        List<FutureTask<TaskHandle>> attempts = new ArrayList<>();
        for (int i = 0; i < submitters; i++) {
            AtomicInteger count = new AtomicInteger();
            executions.add(count);
            attempts.add(callAsync(() -> {
                race.await(5, TimeUnit.SECONDS);
                try {
                    return executor.submit(count::incrementAndGet);
                } catch (RejectedExecutionException rejected) {
                    return null;
                }
            }));
        }
        FutureTask<ShutdownReport> closing = callAsync(() -> {
            race.await(5, TimeUnit.SECONDS);
            return executor.shutdown();
        });
        long deadline = deadline();
        ShutdownReport report = get(closing, deadline);
        assertTrue(report.terminated());
        assertFalse(report.forced());
        assertTrue(report.neverStartedTasks().isEmpty());
        assertAll(java.util.stream.IntStream.range(0, submitters).mapToObj(i -> () -> {
            TaskHandle accepted = get(attempts.get(i), deadline);
            if (accepted != null) {
                accepted.await(Duration.ZERO);
            }
            assertEquals(accepted == null ? 0 : 1, executions.get(i).get());
        }));
    }
}
