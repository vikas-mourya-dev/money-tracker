package com.moneytracker.common.web;

import java.time.Clock;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Fixed one-minute windows held in memory. Good for one app instance; behind several instances, move the counters
 * to Redis or the database, or let the gateway limit.
 */
public class RateLimiter {

    static final long WINDOW_MS = 60_000;
    private static final int MAX_KEYS = 100_000;

    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** The result of one check: allowed, or refused with the seconds to wait. */
    public record Decision(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    private record Window(long start, AtomicInteger count) {
    }

    public Decision check(String key, int limit) {
        long now = clock.millis();
        long start = now - (now % WINDOW_MS);
        if (windows.size() > MAX_KEYS) {
            evict(start);
        }
        Window w = windows.compute(key, (k, old) -> old == null || old.start() != start
                ? new Window(start, new AtomicInteger()) : old);
        int used = w.count().incrementAndGet();
        if (used > limit) {
            long wait = Math.max(1, (start + WINDOW_MS - now + 999) / 1000);
            return new Decision(false, 0, wait);
        }
        return new Decision(true, limit - used, 0);
    }

    private void evict(long currentStart) {
        for (Iterator<Window> it = windows.values().iterator(); it.hasNext(); ) {
            if (it.next().start() != currentStart) {
                it.remove();
            }
        }
    }
}
