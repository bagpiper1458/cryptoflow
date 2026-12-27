package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;

/**
 * Dedicated CPU workers. Tasks must own their inputs, avoid capturing request
 * context, and cooperate with interruption. The pool stays private to this bean.
 */
public final class BoundedJobExecutor {

    private static final Logger LOG = LoggerFactory.getLogger(BoundedJobExecutor.class);

    private final JobProperties properties;
    private final Object identity = new Object();
    private final ThreadPoolExecutor pool;
    private final AtomicBoolean closing = new AtomicBoolean();
    private final CompletableFuture<ShutdownReport> completion = new CompletableFuture<>();

    public BoundedJobExecutor(JobProperties properties) {
        this.properties = Objects.requireNonNull(properties);
        var factory = Thread.ofPlatform()
            .name("cryptoflow-job-worker-", 1)
            .daemon(false)
            .inheritInheritableThreadLocals(false)
            .factory();

        int workers = properties.workerCount();
        pool = new ThreadPoolExecutor(
            workers, workers, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(properties.queueCapacity()),
            factory, new ThreadPoolExecutor.AbortPolicy()
        );
    }

    /**
     * Accepts one submission without waiting for its execution or a queue slot.
     * @throws RejectedExecutionException if saturated or shutting down
     */
    public TaskHandle submit(Runnable task) {
        Objects.requireNonNull(task, "task");
        if (closing.get()) {
            throw new RejectedExecutionException("Job executor is shutting down");
        }

        // execute preserves the exact queue element for shutdownNow. The pool
        // makes the final admission decision even when shutdown races this call.
        SubmittedTask submission = new SubmittedTask(identity, task);
        pool.execute(submission);
        return submission.handle;
    }

    enum CancellationOrigin { PUBLIC_REMOVAL, SHUTDOWN_DRAIN }
    enum QueuedCancellation { CANCELLED, NOT_QUEUED, SHUTDOWN, REMOVAL_FAILED }

    /** Only the winner of remove can resolve this particular submission. */
    QueuedCancellation tryCancelQueued(TaskHandle handle) {
        Objects.requireNonNull(handle, "handle");
        SubmittedTask task = handle.result;
        if (task == null || task.owner != identity || task.handle != handle) {
            throw new IllegalArgumentException("Invalid submission handle");
        }
        if (closing.get()) {
            return QueuedCancellation.SHUTDOWN;
        }
        if (!pool.remove(task)) {
            return QueuedCancellation.NOT_QUEUED;
        }
        return task.cancelRemoved();
    }

    public boolean isShutdown() {
        return closing.get();
    }

    /** Returns the live pool state, which may change after shutdown returned. */
    public boolean isTerminated() {
        return pool.isTerminated();
    }

    /**
     * One caller owns shutdown. Other callers wait at most the sum of both
     * configured intervals for the same immutable outcome. A later call can
     * retrieve that outcome even if an earlier observer stopped waiting.
     *
     * @throws TimeoutException if an observer's wait expires
     * @throws InterruptedException if an observer is interrupted (flag restored)
     * @throws IllegalStateException if the owner failed to produce a report
     */
    public ShutdownReport shutdown() throws InterruptedException, TimeoutException {
        if (!closing.compareAndSet(false, true)) {
            return awaitShutdown(properties.shutdownGracePeriod()
                .plus(properties.shutdownFinalWait()));
        }

        try {
            ShutdownReport report = stopWorkers();
            completion.complete(report);
            return report;
        } catch (RuntimeException | Error failure) {
            completion.completeExceptionally(failure);
            throw failure;
        }
    }

    ShutdownReport awaitShutdown(Duration timeout) throws InterruptedException, TimeoutException {
        try {
            return completion.get(timeoutNanos(timeout), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Job executor shutdown failed", failure.getCause());
        }
    }

    private ShutdownReport stopWorkers() {
        boolean interrupted = false;
        try {
            pool.shutdown();
            try {
                if (pool.awaitTermination(
                        properties.shutdownGracePeriod().toNanos(), TimeUnit.NANOSECONDS)) {
                    return new ShutdownReport(false, true, false, List.of());
                }
            } catch (InterruptedException stopWaiting) {
                interrupted = true;
            }

            List<TaskHandle> neverStarted = new ArrayList<>();
            for (Runnable pending : pool.shutdownNow()) {
                SubmittedTask task = (SubmittedTask) pending;
                task.origin = CancellationOrigin.SHUTDOWN_DRAIN;
                task.cancel(false);
                neverStarted.add(task.handle);
            }

            // Repeated interruptions must not restart the final wait budget.
            long deadline = System.nanoTime() + properties.shutdownFinalWait().toNanos();
            long remaining;
            while (!pool.isTerminated() && (remaining = deadline - System.nanoTime()) > 0) {
                try {
                    pool.awaitTermination(remaining, TimeUnit.NANOSECONDS);
                } catch (InterruptedException stopWaiting) {
                    interrupted = true;
                }
            }
            boolean terminated = pool.isTerminated();
            if (!terminated) {
                LOG.warn("Job workers still active after the final shutdown wait.");
            }
            return new ShutdownReport(true, terminated, interrupted, neverStarted);
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static long timeoutNanos(Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        if (timeout.isNegative()) {
            throw new IllegalArgumentException("Timeout must be non-negative");
        }
        try {
            return timeout.toNanos();
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException("Timeout exceeds the nanosecond range", overflow);
        }
    }

    /** One read-only identity per accepted submission, even for a reused Runnable. */
    public static final class TaskHandle {

        private final SubmittedTask result;

        private TaskHandle(SubmittedTask result) {
            this.result = result;
        }

        CancellationOrigin cancellationOrigin() {
            return result.origin;
        }

        boolean confirmedPublicCancellation() {
            return result.isCancelled() && result.origin == CancellationOrigin.PUBLIC_REMOVAL;
        }

        public boolean isDone() {
            return result.isDone();
        }

        /**
         * Zero polls immediately. Timeout and interruption only end this wait.
         * @throws NullPointerException for null
         * @throws IllegalArgumentException for negative or unrepresentable nanoseconds
         * @throws java.util.concurrent.CancellationException for a removed or drained submission
         */
        public void await(Duration timeout)
                throws InterruptedException, ExecutionException, TimeoutException {
            result.get(timeoutNanos(timeout), TimeUnit.NANOSECONDS);
        }
    }

    private static final class SubmittedTask extends FutureTask<Void> {

        private final Object owner;
        private final TaskHandle handle = new TaskHandle(this);
        // Written only by the exclusive queue remover, before Future completion.
        private volatile CancellationOrigin origin;

        private SubmittedTask(Object owner, Runnable task) {
            super(task, null);
            this.owner = owner;
        }

        private QueuedCancellation cancelRemoved() {
            origin = CancellationOrigin.PUBLIC_REMOVAL;
            boolean cancellationThrew = false;
            try {
                cancel(false);
            } catch (RuntimeException failure) {
                // A completion callback can fail after the Future has already transitioned.
                cancellationThrew = true;
            }
            // No worker can run this task. Resolve waiters even if cancellation failed.
            if (!isDone()) {
                try {
                    setException(new IllegalStateException("Unable to confirm queue cancellation"));
                } catch (RuntimeException failure) {
                    LOG.error("Exceptional completion of a removed task failed.");
                }
            }
            if (cancellationThrew) {
                LOG.warn("Queue cancellation raised an exception. Using the actual Future outcome.");
            }
            return isCancelled() ? QueuedCancellation.CANCELLED : QueuedCancellation.REMOVAL_FAILED;
        }

        @Override
        protected void done() {
            if (state() == State.FAILED) {
                // The handle retains the cause. Never log the task or its exception.
                LOG.error("Background task execution failed.");
            }
        }

        @Override
        public String toString() {
            // AbortPolicy includes the queue element in its exception message.
            return "Job submission";
        }
    }

    /**
     * Snapshot at the end of the owner's shutdown procedure. A false terminated
     * flag remains false even if the last worker exits later. Consult
     * BoundedJobExecutor.isTerminated() for current state.
     */
    public record ShutdownReport(
        boolean forced,
        boolean terminated,
        boolean interrupted,
        List<TaskHandle> neverStartedTasks
    ) {
        public ShutdownReport {
            neverStartedTasks = List.copyOf(neverStartedTasks);
        }
    }
}
