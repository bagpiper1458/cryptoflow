package io.github.bagpiper1458.cryptoflow.job;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import io.github.bagpiper1458.cryptoflow.job.JobService.Rejection;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;

import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobService.Rejection.*;
import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static org.junit.jupiter.api.Assertions.*;

class JobQuotaConcurrencyTest {

    private static final long TTL = Duration.ofMinutes(5).toNanos();

    private record Attempt(int marker, UUID id, Rejection rejection) {}

    private static List<Attempt> compete(Harness h, int firstMarker, int expected) throws Exception {
        var attempts = race(8, WAIT, index -> {
            int marker = firstMarker + index;
            try {
                return new Attempt(marker, h.jobs.submit(1, command(marker)), null);
            } catch (SubmissionRejected rejected) {
                return new Attempt(marker, null, rejected.reason());
            }
        });
        var accepted = attempts.stream().filter(a -> a.id() != null).toList();
        assertEquals(expected, accepted.size());
        attempts.stream().filter(a -> a.id() == null).forEach(a -> assertEquals(ACTIVE_LIMIT, a.rejection()));
        return accepted;
    }

    @Test
    void shouldAtomicallyEnforceActiveQuotaDuringConcurrentValidSubmissions() throws Exception {
        try (var h = new Harness(2, 8)) {
            var entered = new CountDownLatch(2);
            var releaseOne = new CountDownLatch(1);
            var releaseOthers = new CountDownLatch(1);
            var first = new AtomicInteger();
            h.verify = (cmd, tick) -> {
                boolean leader = first.compareAndSet(0, cmd.vectorCount());
                entered.countDown();
                await(leader ? releaseOne : releaseOthers);
                return h.processor.verify(cmd, tick);
            };
            try {
                var initial = compete(h, 1, 2);
                await(entered);
                var completed = initial.stream().filter(a -> a.marker() == first.get()).findFirst().orElseThrow();
                // The other worker stays blocked, so this fence runs only after the leader returns.
                releaseOne.countDown();
                h.pool.submit(() -> {}).await(WAIT);
                assertEquals(SUCCEEDED, h.snapshot(1, completed.id()).status());
                var replacement = compete(h, 9, 1).getFirst();
                releaseOthers.countDown();
                h.finish();
                var accepted = List.of(initial.getFirst(), initial.getLast(), replacement);
                assertEquals(3, accepted.stream().map(Attempt::id).distinct().count());
                assertEquals(accepted.stream().map(Attempt::marker).sorted().toList(),
                    h.invocations.stream().sorted().toList());
                for (var job : accepted) {
                    assertEquals(job.marker(), h.snapshot(1, job.id()).result().vectorsVerified());
                }
            } finally {
                releaseOne.countDown();
                releaseOthers.countDown();
            }
        }
    }

    @Test
    void shouldRecoverAllOwnerQuotasAfterRepeatedExecutorRejections() throws Exception {
        try (var h = new Harness(1, 1)) {
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            h.verify = (cmd, start) -> {
                entered.countDown();
                await(release);
                return h.processor.verify(cmd, start);
            };
            try {
                h.jobs.submit(1, command(1));
                await(entered);
                h.jobs.submit(1, command(2));
                // Even unbound reservations count as active. Let both callers reach the saturated pool.
                for (int batch = 0; batch < 20; batch++) {
                    int base = 3 + batch * 2;
                    var reasons = race(2, WAIT, i -> assertThrows(SubmissionRejected.class,
                        () -> h.jobs.submit(2, command(base + i))).reason());
                    reasons.forEach(reason -> assertEquals(SATURATED, reason));
                }
            } finally {
                release.countDown();
            }
            h.finish();
            assertEquals(List.of(1, 2), List.copyOf(h.invocations));
            var retained = new HashSet<UUID>();
            for (int marker = 43; marker < 75; marker++) {
                var id = h.jobs.submit(2, command(marker));
                assertTrue(retained.add(id));
                h.finish();
                assertEquals(SUCCEEDED, h.snapshot(2, id).status());
            }
            assertEquals(RETAINED_LIMIT, assertThrows(SubmissionRejected.class,
                () -> h.jobs.submit(2, command(75))).reason());
            h.ticks.set(TTL - 1);
            retained.forEach(id -> assertEquals(SUCCEEDED, h.snapshot(2, id).status()));
            h.ticks.incrementAndGet();
            UUID recovered = h.jobs.submit(2, command(76));
            h.finish();
            assertEquals(SUCCEEDED, h.snapshot(2, recovered).status());
            retained.forEach(id -> assertTrue(h.jobs.findOwned(2, id).isEmpty()));
            assertEquals(35, h.invocations.size());
            assertEquals(IntStream.range(43, 75).boxed().toList(), h.invocations.stream().skip(2).limit(32).toList());
            assertEquals(76, List.copyOf(h.invocations).getLast());
        }
    }

    @Test
    void shouldPreserveRegistryCapacityDuringConcurrentAdmissionAndExpiry() throws Exception {
        try (var h = new Harness(2, 8)) {
            // Two results expire at TTL. The other 252 results are one tick younger.
            var expired = new HashSet<UUID>();
            UUID retained = null;
            for (int i = 0; i < 254; i++) {
                if (i == 2) {
                    h.ticks.incrementAndGet();
                }
                long owner = 1 + i / 32;
                UUID id = h.jobs.submit(owner, command(1));
                var handle = h.handles.remove();
                handle.await(WAIT);
                assertEquals(SUCCEEDED, h.snapshot(owner, id).status());
                if (i < 2) {
                    expired.add(id);
                } else {
                    retained = id;
                }
            }
            assertEquals(254, h.invocations.size());
            assertEquals(2, expired.size());
            h.ticks.set(TTL - 1);
            var release = new CountDownLatch(1);
            var running = new CountDownLatch(2);
            h.verify = (cmd, start) -> {
                running.countDown();
                await(release);
                return h.processor.verify(cmd, start);
            };
            try {
                UUID active = h.jobs.submit(20, command(2));
                var winners = competeGlobally(h, 30, 1, expired, true);
                await(running);
                assertEquals(RUNNING, h.snapshot(20, active).status());
                h.ticks.incrementAndGet();
                var recovered = competeGlobally(h, 40, 2, expired, false);
                assertEquals(RUNNING, h.snapshot(20, active).status());
                assertEquals(RUNNING, h.snapshot(winners.getFirst().marker(), winners.getFirst().id()).status());
                assertEquals(SUCCEEDED, h.snapshot(8, retained).status());
                for (var job : recovered) {
                    assertEquals(QUEUED, h.snapshot(job.marker(), job.id()).status());
                }
                assertEquals(GLOBAL_CAPACITY, assertThrows(SubmissionRejected.class,
                    () -> h.jobs.submit(50, command(50))).reason());
                release.countDown();
                h.finish();
                assertEquals(SUCCEEDED, h.snapshot(20, active).status());
                for (var job : List.of(winners.getFirst(), recovered.getFirst(), recovered.getLast())) {
                    assertEquals(job.marker(), h.snapshot(job.marker(), job.id()).result().vectorsVerified());
                }
                expired.forEach(id -> assertTrue(h.jobs.findOwned(1, id).isEmpty()));
                assertEquals(258, h.invocations.size());
            } finally {
                release.countDown();
            }
        }
    }

    private static List<Attempt> competeGlobally(Harness h, int base, int expected,
                                                  java.util.Set<UUID> expired, boolean visible) throws Exception {
        var results = race(8, WAIT, i -> {
            if (i < 2) {
                expired.forEach(id -> assertEquals(visible, h.jobs.findOwned(1, id).isPresent()));
                return new Attempt(0, null, null);
            }
            int marker = base + i;
            try {
                return new Attempt(marker, h.jobs.submit(marker, command(marker)), null);
            } catch (SubmissionRejected rejected) {
                assertEquals(GLOBAL_CAPACITY, rejected.reason());
                return new Attempt(marker, null, rejected.reason());
            }
        });
        var accepted = results.stream().filter(a -> a.id() != null).toList();
        assertEquals(expected, accepted.size());
        return accepted;
    }
}
