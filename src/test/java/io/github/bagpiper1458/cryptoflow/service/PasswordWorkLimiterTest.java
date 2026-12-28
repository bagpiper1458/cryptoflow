package io.github.bagpiper1458.cryptoflow.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import io.github.bagpiper1458.cryptoflow.config.AuthenticationResourceProperties;
import io.github.bagpiper1458.cryptoflow.exception.AuthenticationCapacityExceededException;

import static org.junit.jupiter.api.Assertions.*;

class PasswordWorkLimiterTest {

    private static final int CALLERS = 6;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<Runnable> work = new AtomicReference<>(() -> {});

    private final PasswordEncoder delegate = new PasswordEncoder() {
        @Override
        public String encode(CharSequence rawPassword) {
            calls.incrementAndGet();
            work.get().run();
            return "encoded-" + rawPassword;
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            calls.incrementAndGet();
            work.get().run();
            return ("encoded-" + rawPassword).equals(encodedPassword);
        }
    };

    private PasswordWorkLimiter limiter(int capacity) {
        return new PasswordWorkLimiter(delegate, new AuthenticationResourceProperties(capacity));
    }

    private static void stopWorkers(ExecutorService workers) throws InterruptedException {
        workers.shutdownNow();
        assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS));
    }

    private static void await(CountDownLatch signal) {
        try {
            assertTrue(signal.await(10, TimeUnit.SECONDS), "Timed out waiting for a test signal");
        } catch (InterruptedException unexpected) {
            Thread.currentThread().interrupt();
            throw new AssertionError(unexpected);
        }
    }

    @Test
    void executesSynchronouslyAndReturnsBothDelegateResults() {
        var limiter = limiter(1);
        Thread caller = Thread.currentThread();
        work.set(() -> assertSame(caller, Thread.currentThread()));
        String encoded = limiter.encode("sample");
        assertEquals("encoded-sample", encoded);
        assertTrue(limiter.matches("sample", encoded));
        assertFalse(limiter.matches("other", encoded));
        assertEquals(3, calls.get());
    }

    // Refill the one slot, then require a rejection before allowing its holder to exit.
    private void verifyOneSlot(PasswordWorkLimiter limiter, boolean holdEncode) throws Exception {
        int before = calls.get();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        work.set(() -> {
            entered.countDown();
            await(release);
        });
        var workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> holder = workers.submit(() -> holdEncode
                ? "encoded-sample".equals(limiter.encode("sample"))
                : limiter.matches("sample", "encoded-sample"));
            await(entered);
            for (int i = 0; i < 2; i++) {
                workers.submit(() -> assertThrows(AuthenticationCapacityExceededException.class, () -> {
                    if (holdEncode) {
                        limiter.matches("other", "encoded-other");
                    } else {
                        limiter.encode("other");
                    }
                })).get(5, TimeUnit.SECONDS);
            }
            assertEquals(before + 1, calls.get());
            assertFalse(holder.isDone());
            release.countDown();
            assertTrue(holder.get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            stopWorkers(workers);
        }
    }

    @Test
    void encodeAndMatchesShareOneSlotAcrossRepeatedRejectionAndRecovery() throws Exception {
        var limiter = limiter(1);
        for (int round = 0; round < 6; round++) {
            verifyOneSlot(limiter, round % 2 == 0);
        }
        assertEquals(6, calls.get());
    }

    @Test
    void propagatesTheOriginalRuntimeExceptionAndReleasesExactlyOnce() throws Exception {
        var limiter = limiter(1);
        var failure = new IllegalStateException("Controlled encoder failure");
        work.set(() -> { throw failure; });
        assertSame(failure, assertThrows(IllegalStateException.class, () -> limiter.encode("sample")));
        verifyOneSlot(limiter, false);
    }

    @Test
    void propagatesTheOriginalErrorAndReleasesExactlyOnce() throws Exception {
        var limiter = limiter(1);
        var failure = new AssertionError("Controlled verification failure");
        work.set(() -> { throw failure; });
        assertSame(failure, assertThrows(AssertionError.class, () -> limiter.matches("sample", "unused")));
        verifyOneSlot(limiter, true);
    }

    @Test
    void simultaneousCallersCannotOverbookTheDelegate() throws Exception {
        int capacity = 2;
        var limiter = limiter(capacity);
        var start = new CyclicBarrier(CALLERS);
        var entered = new CountDownLatch(capacity);
        var rejected = new CountDownLatch(CALLERS - capacity);
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        work.set(() -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                entered.countDown();
                await(release);
            } finally {
                active.decrementAndGet();
            }
        });
        List<Future<Boolean>> outcomes = new ArrayList<>();
        var workers = Executors.newFixedThreadPool(CALLERS);
        try {
            for (int i = 0; i < CALLERS; i++) {
                boolean encode = i % 2 == 0;
                outcomes.add(workers.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    try {
                        if (encode) {
                            assertEquals("encoded-sample", limiter.encode("sample"));
                        } else {
                            assertTrue(limiter.matches("sample", "encoded-sample"));
                        }
                        return true;
                    } catch (AuthenticationCapacityExceededException expected) {
                        rejected.countDown();
                        return false;
                    }
                }));
            }
            await(entered);
            await(rejected);
            assertEquals(capacity, active.get());
            assertEquals(capacity, calls.get());
            release.countDown();
            int admitted = 0;
            for (var outcome : outcomes) {
                if (outcome.get(5, TimeUnit.SECONDS)) {
                    admitted++;
                }
            }
            assertEquals(capacity, admitted);
            assertEquals(capacity, peak.get());
            assertEquals(0, active.get());
        } finally {
            release.countDown();
            stopWorkers(workers);
        }
    }

    @Test
    void interruptCannotReleaseCapacityWhileTheDelegateIsStillRunning() throws Exception {
        var limiter = limiter(1);
        var thread = new AtomicReference<Thread>();
        var entered = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        work.set(() -> {
            thread.set(Thread.currentThread());
            entered.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
                fail("No interrupt received");
            } catch (InterruptedException expected) {
                interrupted.countDown();
                await(release);
                Thread.currentThread().interrupt();
            }
        });
        var workers = Executors.newFixedThreadPool(2);
        try {
            var holder = workers.submit(() -> {
                limiter.encode("sample");
                return Thread.currentThread().isInterrupted();
            });
            await(entered);
            thread.get().interrupt();
            await(interrupted);
            assertFalse(holder.isDone());
            workers.submit(() -> assertThrows(AuthenticationCapacityExceededException.class,
                () -> limiter.matches("other", "unused"))).get(5, TimeUnit.SECONDS);
            assertEquals(1, calls.get());
            release.countDown();
            assertTrue(holder.get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            stopWorkers(workers);
        }
        verifyOneSlot(limiter, false);
    }

    @Test
    void preservesAnExistingInterruptFlagThroughAdmissionAndReturn() throws Exception {
        var limiter = limiter(1);
        work.set(() -> assertTrue(Thread.currentThread().isInterrupted()));
        var workers = Executors.newSingleThreadExecutor();
        try {
            workers.submit(() -> {
                Thread.currentThread().interrupt();
                assertTrue(limiter.matches("sample", "encoded-sample"));
                assertTrue(Thread.currentThread().isInterrupted());
            }).get(5, TimeUnit.SECONDS);
        } finally {
            stopWorkers(workers);
        }
        assertEquals(1, calls.get());
    }
}
