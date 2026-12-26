package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.ShutdownReport;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor.TaskHandle;
import io.github.bagpiper1458.cryptoflow.job.JobService.Rejection;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;

/**
 * One lock protects admission and all entry mutations. Deriving quotas from
 * at most 256 entries avoids separate counters and double-release paths.
 */
final class JobRegistry {

    private static final int CAPACITY = 256;
    private static final int ACTIVE_PER_OWNER = 2;
    private static final int RETAINED_PER_OWNER = 32;
    private static final long QUEUE_LIMIT = Duration.ofSeconds(30).toNanos();
    private static final Duration RETENTION = Duration.ofMinutes(5);

    private final Object lock = new Object();
    private final Map<UUID, Entry> entries = new HashMap<>();
    private final Clock clock;
    private final LongSupplier ticks;
    private boolean closed;
    private Moment drainedAt;

    JobRegistry(Clock clock, LongSupplier ticks) {
        this.clock = clock;
        this.ticks = ticks;
    }

    record Ticket(UUID id) {}
    private record Moment(Instant utc, long tick) {}
    private record Outcome(JobStatus status, MatrixJobResult result, FailureCode failure, Moment at) {}
    private record Probe(Entry entry, TaskHandle handle) {}

    private static final class Entry {
        final Ticket ticket;
        final long owner;
        final Moment submitted;
        TaskHandle handle;
        Moment started;
        Outcome pending;
        Outcome terminal;

        Entry(Ticket ticket, long owner, Moment submitted) {
            this.ticket = ticket;
            this.owner = owner;
            this.submitted = submitted;
        }

        JobSnapshot snapshot() {
            Instant start = started == null ? null : started.utc();
            if (terminal == null) {
                return new JobSnapshot(ticket.id(), started == null ? QUEUED : RUNNING,
                    submitted.utc(), start, null, null, null, null);
            }
            Instant end = terminal.at().utc();
            return new JobSnapshot(ticket.id(), terminal.status(), submitted.utc(), start,
                end, end.plus(RETENTION), terminal.result(), terminal.failure());
        }

        void finish(Outcome outcome) {
            terminal = outcome;
            handle = null;
            pending = null;
        }
    }

    Ticket reserve(long owner) {
        requireOwner(owner);
        refresh();
        Ticket ticket = new Ticket(UUID.randomUUID());
        Moment submitted = now();
        synchronized (lock) {
            if (closed) {
                throw new SubmissionRejected(Rejection.SHUTDOWN);
            }
            expire(submitted.tick());
            if (entries.size() >= CAPACITY) {
                throw new SubmissionRejected(Rejection.GLOBAL_CAPACITY);
            }
            int retained = 0;
            int active = 0;
            for (Entry entry : entries.values()) {
                if (entry.owner == owner) {
                    retained++;
                    if (entry.terminal == null) {
                        active++;
                    }
                }
            }
            if (active >= ACTIVE_PER_OWNER) {
                throw new SubmissionRejected(Rejection.ACTIVE_LIMIT);
            }
            if (retained >= RETAINED_PER_OWNER) {
                throw new SubmissionRejected(Rejection.RETAINED_LIMIT);
            }
            if (entries.putIfAbsent(ticket.id(), new Entry(ticket, owner, submitted)) != null) {
                throw new IllegalStateException("Duplicate job identifier");
            }
            return ticket;
        }
    }

    void reject(Ticket ticket) {
        synchronized (lock) {
            Entry entry = requireQueued(ticket);
            if (entry.handle != null) {
                throw new IllegalStateException("Already accepted");
            }
            entries.remove(ticket.id());
        }
    }

    void bind(Ticket ticket, TaskHandle handle) {
        synchronized (lock) {
            Entry entry = requireActive(ticket);
            if (entry.handle != null) {
                throw new IllegalStateException("Already bound");
            }
            entry.handle = Objects.requireNonNull(handle);
        }
        // The task may already have returned, failed or been drained.
        refresh();
    }

    /** Empty means the queue budget elapsed before dispatch. */
    OptionalLong start(Ticket ticket) {
        Moment start = now();
        synchronized (lock) {
            Entry entry = requireQueued(ticket);
            if (start.tick() - entry.submitted.tick() >= QUEUE_LIMIT) {
                entry.pending = new Outcome(FAILED, null, FailureCode.QUEUE_TIMEOUT, start);
                return OptionalLong.empty();
            }
            entry.started = start;
            return OptionalLong.of(start.tick());
        }
    }

    void succeed(Ticket ticket, MatrixJobResult result) {
        publish(ticket, new Outcome(SUCCEEDED, Objects.requireNonNull(result), null, now()));
    }

    void fail(Ticket ticket, FailureCode code) {
        if (code == FailureCode.QUEUE_TIMEOUT) {
            throw new IllegalArgumentException("Queue timeout applies only before execution");
        }
        publish(ticket, new Outcome(FAILED, null, Objects.requireNonNull(code), now()));
    }

    void cancel(Ticket ticket) {
        publish(ticket, new Outcome(CANCELLED, null, null, now()));
    }

    private void publish(Ticket ticket, Outcome outcome) {
        synchronized (lock) {
            Entry entry = requireActive(ticket);
            if (entry.started == null || entry.pending != null) {
                throw new IllegalStateException("Expected a running job without an outcome");
            }
            entry.pending = outcome;
        }
    }

    Optional<JobSnapshot> findOwned(long owner, UUID id) {
        requireOwner(owner);
        Objects.requireNonNull(id);
        refresh();
        long tick = ticks.getAsLong();
        synchronized (lock) {
            expire(tick);
            Entry entry = entries.get(id);
            if (entry == null || entry.owner != owner
                    || (entry.handle == null && entry.terminal == null)) {
                return Optional.empty();
            }
            return Optional.of(entry.snapshot());
        }
    }

    void stopAdmission() {
        synchronized (lock) {
            closed = true;
        }
    }

    void reconcile(ShutdownReport report) {
        Moment observed = now();
        synchronized (lock) {
            if (drainedAt == null && !report.neverStartedTasks().isEmpty()) {
                // There is only one drain per executor. Keep its time, never its handles.
                drainedAt = observed;
                for (Entry entry : entries.values()) {
                    if (entry.handle != null && report.neverStartedTasks().contains(entry.handle)) {
                        finishDrained(entry, drainedAt);
                    }
                }
            }
        }
        refresh();
        long tick = ticks.getAsLong();
        synchronized (lock) {
            expire(tick);
        }
    }

    private void refresh() {
        var probes = new ArrayList<Probe>();
        synchronized (lock) {
            for (Entry entry : entries.values()) {
                if (entry.handle != null && entry.handle.isDone()) {
                    probes.add(new Probe(entry, entry.handle));
                }
            }
        }
        for (Probe probe : probes) {
            observe(probe);
        }
    }

    private enum Completion { RETURNED, THREW, DRAINED }

    private void observe(Probe probe) {
        Completion completion;
        try {
            probe.handle().await(Duration.ZERO);
            completion = Completion.RETURNED;
        } catch (CancellationException drained) {
            completion = Completion.DRAINED;
        } catch (ExecutionException failed) {
            completion = Completion.THREW;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return;
        } catch (TimeoutException incomplete) {
            return;
        }

        Moment observed = now();
        synchronized (lock) {
            Entry entry = probe.entry();
            if (entries.get(entry.ticket.id()) != entry || entry.handle != probe.handle()) {
                return;
            }
            if (completion == Completion.DRAINED) {
                // Only never-started submissions can be cancelled by this executor.
                finishDrained(entry, drainedAt == null ? observed : drainedAt);
            } else if (completion == Completion.THREW || entry.pending == null) {
                Moment at = entry.pending == null ? observed : entry.pending.at();
                entry.finish(new Outcome(FAILED, null, FailureCode.EXECUTION_FAILED, at));
            } else {
                entry.finish(entry.pending);
            }
        }
    }

    private static void finishDrained(Entry entry, Moment at) {
        if (entry.started != null || entry.pending != null) {
            throw new IllegalStateException("Cannot drain a dispatched job");
        }
        entry.finish(new Outcome(CANCELLED, null, null, at));
    }

    private Entry requireActive(Ticket ticket) {
        Entry entry = entries.get(ticket.id());
        if (entry == null || entry.ticket != ticket || entry.terminal != null) {
            throw new IllegalStateException("Inactive or unknown submission");
        }
        return entry;
    }

    private Entry requireQueued(Ticket ticket) {
        Entry entry = requireActive(ticket);
        if (entry.started != null || entry.pending != null) {
            throw new IllegalStateException("Job already dispatched");
        }
        return entry;
    }

    private void expire(long tick) {
        entries.values().removeIf(entry -> entry.terminal != null
            && tick - entry.terminal.at().tick() >= RETENTION.toNanos());
    }

    private Moment now() {
        return new Moment(clock.instant(), ticks.getAsLong());
    }

    private static void requireOwner(long owner) {
        if (owner <= 0) {
            throw new IllegalArgumentException("Expected a trusted positive user ID");
        }
    }
}
