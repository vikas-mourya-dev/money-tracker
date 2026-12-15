package com.moneytracker.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import com.moneytracker.common.web.RateLimiter;
import org.junit.jupiter.api.Test;

/** The limiter alone, with a clock the test moves. */
class RateLimiterTests {

    private final AtomicLong now = new AtomicLong(Instant.parse("2026-12-15T10:00:10Z").toEpochMilli());
    private final RateLimiter limiter = new RateLimiter(new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(now.get());
        }
    });

    @Test
    void refusesAfterTheLimitUntilTheNextMinute() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.check("ip-1", 3).allowed()).isTrue();
        }
        RateLimiter.Decision refused = limiter.check("ip-1", 3);
        assertThat(refused.allowed()).isFalse();
        assertThat(refused.retryAfterSeconds()).isEqualTo(50);
        assertThat(limiter.check("ip-2", 3).allowed()).isTrue(); // other clients are not affected

        now.addAndGet(50_000);
        assertThat(limiter.check("ip-1", 3).allowed()).isTrue();
        assertThat(limiter.check("ip-1", 3).remaining()).isEqualTo(1);
    }
}
