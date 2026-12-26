package io.github.bagpiper1458.cryptoflow.security;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Admission;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Route;

import static io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Decision.*;
import static io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Route.*;
import static org.junit.jupiter.api.Assertions.*;

public class JobRateLimiterTest {

    /** Keep the HTTP race suite in one deterministic window. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class FixedWindowClock {
        @Bean
        @Primary
        JobRateLimiter controlledLimiter() {
            return new JobRateLimiter(() -> 0L, 1024);
        }
    }

    private static final long MINUTE = Duration.ofMinutes(1).toNanos();
    private final AtomicLong ticks = new AtomicLong();
    private final JobRateLimiter limiter = new JobRateLimiter(ticks::get, 1024);

    @ParameterizedTest
    @CsvSource({"SUBMIT,true,120", "POLL,true,600", "SUBMIT,false,10", "POLL,false,60"})
    void limitsExactRollingWindowAcrossCounterWrap(Route route, boolean global, int limit) {
        Supplier<Admission> attempt = () -> global ? limiter.global(route) : limiter.user(route, 1);
        ticks.set(Long.MAX_VALUE - 100);
        assertEquals(ALLOW, attempt.get().decision());
        ticks.incrementAndGet();
        for (int i = 1; i < limit; i++) {
            assertEquals(ALLOW, attempt.get().decision());
        }
        assertEquals(new Admission(LIMITED, 60), attempt.get());
        ticks.addAndGet(MINUTE - 2);
        assertEquals(new Admission(LIMITED, 1), attempt.get());
        ticks.incrementAndGet();
        assertEquals(ALLOW, attempt.get().decision());
        assertEquals(LIMITED, attempt.get().decision());
        ticks.incrementAndGet();
        assertEquals(ALLOW, attempt.get().decision());
    }

    @Test
    void roundsUpRetryAfterWithoutExtendingTheWindowOrBlockingOtherKeys() {
        for (int i = 0; i < 10; i++) {
            limiter.user(SUBMIT, 1);
        }
        ticks.set(Duration.ofSeconds(43).toNanos() - 1);
        assertEquals(new Admission(LIMITED, 18), limiter.user(SUBMIT, 1));
        ticks.incrementAndGet();
        assertEquals(new Admission(LIMITED, 17), limiter.user(SUBMIT, 1));
        assertEquals(ALLOW, limiter.user(POLL, 1).decision());
        assertEquals(ALLOW, limiter.user(SUBMIT, 2).decision());
        assertEquals(ALLOW, limiter.global(SUBMIT).decision());
        ticks.set(MINUTE);
        assertEquals(ALLOW, limiter.user(SUBMIT, 1).decision());
    }

    @Test
    void boundedStorageReclaimsOnlyOwnersWithBothWindowsIdle() {
        for (long id = 1; id <= 1024; id++) {
            assertEquals(ALLOW, limiter.user(SUBMIT, id).decision());
        }
        ticks.set(MINUTE - 1);
        assertEquals(FULL, limiter.user(POLL, 1025).decision());
        assertEquals(ALLOW, limiter.user(POLL, 1).decision());
        ticks.incrementAndGet();
        for (long id = 1025; id <= 2047; id++) {
            assertEquals(ALLOW, limiter.user(POLL, id).decision());
        }
        assertEquals(FULL, limiter.user(SUBMIT, 2048).decision());
        ticks.set(2 * MINUTE - 1);
        assertEquals(ALLOW, limiter.user(SUBMIT, 2048).decision());
    }

    @ParameterizedTest
    @CsvSource({"SUBMIT,true,120", "POLL,true,600", "SUBMIT,false,10", "POLL,false,60"})
    void concurrentCallersCannotOverbookLastThreeSlots(Route route, boolean global, int limit)
            throws Exception {
        Supplier<Admission> attempt = () -> global ? limiter.global(route) : limiter.user(route, 1);
        for (int i = 0; i < limit - 3; i++) {
            assertEquals(ALLOW, attempt.get().decision());
        }
        var start = new CyclicBarrier(8);
        var pool = Executors.newFixedThreadPool(8);
        var calls = new ArrayList<Future<Admission>>();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            for (int i = 0; i < 8; i++) {
                calls.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return attempt.get();
                }));
            }
            int allowed = 0;
            for (var call : calls) {
                var result = call.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                if (result.decision() == ALLOW) {
                    allowed++;
                } else {
                    assertEquals(new Admission(LIMITED, 60), result);
                }
            }
            assertEquals(3, allowed);
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }
}
