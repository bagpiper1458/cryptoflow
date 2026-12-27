package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobRegistry.Ticket;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

/** Internal service. The authenticated boundary must supply the trusted owner ID. */
@Service
public final class JobService {

    private static final Logger LOG = LoggerFactory.getLogger(JobService.class);

    private final BoundedJobExecutor executor;
    private final JobRegistry registry;
    private final Verification verification;
    private final Function<Runnable, TaskHandle> submitter;

    @Autowired
    public JobService(BoundedJobExecutor executor) {
        this(executor, new JobRegistry(Clock.systemUTC(), System::nanoTime),
            new MatrixJobProcessor(System::nanoTime)::verify, executor::submit);
    }

    @FunctionalInterface
    interface Verification {
        MatrixJobResult verify(MatrixJobCommand command, long started)
            throws InterruptedException, TimeoutException;
    }

    JobService(BoundedJobExecutor executor, JobRegistry registry, Verification verification,
               Function<Runnable, TaskHandle> submitter) {
        this.executor = executor;
        this.registry = registry;
        this.verification = verification;
        this.submitter = submitter;
    }

    public enum Rejection { GLOBAL_CAPACITY, ACTIVE_LIMIT, RETAINED_LIMIT, SATURATED, SHUTDOWN }

    public static final class SubmissionRejected extends RejectedExecutionException {
        private final Rejection reason;

        SubmissionRejected(Rejection reason) {
            super(reason.name());
            this.reason = reason;
        }

        public Rejection reason() {
            return reason;
        }
    }

    public UUID submit(long authenticatedUserId, MatrixJobCommand command) {
        Objects.requireNonNull(command, "command");
        Ticket ticket = registry.reserve(authenticatedUserId);
        TaskHandle handle;
        try {
            handle = submitter.apply(() -> execute(ticket, command));
        } catch (RejectedExecutionException rejected) {
            registry.reject(ticket);
            throw new SubmissionRejected(executor.isShutdown() ? Rejection.SHUTDOWN : Rejection.SATURATED);
        } catch (RuntimeException | Error failure) {
            registry.reject(ticket);
            throw failure;
        }
        registry.bind(ticket, handle);
        return ticket.id();
    }

    public sealed interface Cancellation {
        record Confirmed(JobSnapshot snapshot) implements Cancellation {}
        enum Refused implements Cancellation { NOT_FOUND, NOT_CANCELLABLE, UNAVAILABLE, OPERATION_FAILED }
    }

    public Cancellation cancelOwned(long authenticatedUserId, UUID jobId) {
        return registry.cancelOwned(authenticatedUserId, jobId, executor::tryCancelQueued);
    }

    public Optional<JobSnapshot> findOwned(long authenticatedUserId, UUID jobId) {
        return registry.findOwned(authenticatedUserId, jobId);
    }

    public JobPage listOwned(long authenticatedUserId, JobListQuery query) {
        Objects.requireNonNull(query, "query");
        return JobPage.from(registry.snapshotsOwned(authenticatedUserId), query);
    }

    private void execute(Ticket ticket, MatrixJobCommand command) {
        var start = registry.start(ticket);
        if (start.isEmpty()) {
            return;
        }
        MatrixJobResult result;
        try {
            result = Objects.requireNonNull(verification.verify(command, start.getAsLong()));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            registry.cancel(ticket);
            return;
        } catch (TimeoutException elapsed) {
            registry.fail(ticket, FailureCode.EXECUTION_TIMEOUT);
            return;
        } catch (RuntimeException failure) {
            registry.fail(ticket, FailureCode.EXECUTION_FAILED);
            return;
        } catch (Error fatal) {
            registry.fail(ticket, FailureCode.EXECUTION_FAILED);
            throw fatal;
        }
        registry.succeed(ticket, result);
    }

    // Constructor injection makes this bean a dependent of the executor.
    // Consume the report here, before Spring calls the executor's own destroy method.
    @PreDestroy
    void shutdown() {
        registry.stopAdmission();
        try {
            registry.reconcile(executor.shutdown());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            LOG.warn("Job shutdown observation interrupted. Reconciliation is incomplete.");
        } catch (TimeoutException timeout) {
            LOG.warn("Job shutdown observation timed out. Reconciliation is incomplete.");
        }
    }
}
