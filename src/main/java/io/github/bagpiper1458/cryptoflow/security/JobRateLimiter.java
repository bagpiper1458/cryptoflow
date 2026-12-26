package io.github.bagpiper1458.cryptoflow.security;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/** Two global windows and at most 1,024 authenticated owners per application instance. */
public final class JobRateLimiter {

    enum Route { SUBMIT, POLL }
    enum Decision { ALLOW, LIMITED, FULL }
    record Admission(Decision decision, long retryAfterSeconds) {}

    private static final long SECOND = Duration.ofSeconds(1).toNanos();
    private static final long WINDOW = 60 * SECOND;
    private static final Admission ALLOWED = new Admission(Decision.ALLOW, 0);
    private static final Admission FULL = new Admission(Decision.FULL, 0);

    private final LongSupplier clock;
    private final int capacity;
    private final Windows global = new Windows(120, 600);
    private final Map<Long, Windows> owners = new HashMap<>();

    public JobRateLimiter() {
        this(System::nanoTime, 1024);
    }

    JobRateLimiter(LongSupplier clock, int capacity) {
        if (capacity < 1 || capacity > 1024) {
            throw new IllegalArgumentException("Invalid limiter capacity");
        }
        this.clock = clock;
        this.capacity = capacity;
    }

    synchronized Admission global(Route route) {
        return global.forRoute(route).admit(clock.getAsLong());
    }

    synchronized Admission user(Route route, long owner) {
        long now = clock.getAsLong();
        Windows windows = owners.get(owner);
        if (windows == null) {
            // Reclaim only fully idle keys. Bounded scan, never evict a live window.
            owners.values().removeIf(value -> value.idle(now));
            if (owners.size() >= capacity) {
                return FULL;
            }
            windows = new Windows(10, 60);
            owners.put(owner, windows);
        }
        return windows.forRoute(route).admit(now);
    }

    private record Windows(Window submissions, Window polls) {
        Windows(int submissions, int polls) {
            this(new Window(submissions), new Window(polls));
        }

        Window forRoute(Route route) {
            return route == Route.SUBMIT ? submissions : polls;
        }

        boolean idle(long now) {
            return submissions.empty(now) && polls.empty(now);
        }
    }

    private static final class Window {
        private final long[] accepted;
        private int head;
        private int size;

        Window(int limit) {
            accepted = new long[limit];
        }

        boolean empty(long now) {
            while (size > 0 && now - accepted[head] >= WINDOW) {
                head = (head + 1) % accepted.length;
                size--;
            }
            return size == 0;
        }

        Admission admit(long now) {
            empty(now);
            if (size == accepted.length) {
                long remaining = WINDOW - (now - accepted[head]);
                return new Admission(Decision.LIMITED, Math.ceilDiv(remaining, SECOND));
            }
            accepted[(head + size) % accepted.length] = now;
            size++;
            return ALLOWED;
        }
    }
}
