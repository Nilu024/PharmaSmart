package com.pharmasmart.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {

    /** Clock that can be moved forward. */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-14T10:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId z) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void blocksAfterTooManyFailuresAndRecoversAfterTheWindow() {
        MutableClock clock = new MutableClock();
        LoginRateLimiter limiter = new LoginRateLimiter(3, 15, clock);
        assertThat(limiter.isBlocked("1.1.1.1", "a@x.in")).isFalse();
        for (int i = 0; i < 3; i++) { limiter.recordFailure("1.1.1.1", "a@x.in"); }
        assertThat(limiter.isBlocked("2.2.2.2", "A@x.in")).isTrue();      // same user, other IP, case-insensitive
        assertThat(limiter.isBlocked("2.2.2.2", "b@x.in")).isFalse();     // other user unaffected
        clock.now = clock.now.plus(Duration.ofMinutes(16));
        assertThat(limiter.isBlocked("1.1.1.1", "a@x.in")).isFalse();
    }

    @Test
    void successfulLoginClearsTheUsersFailures() {
        LoginRateLimiter limiter = new LoginRateLimiter(2, 15, new MutableClock());
        limiter.recordFailure("1.1.1.1", "a@x.in");
        limiter.recordFailure("1.1.1.1", "a@x.in");
        assertThat(limiter.isBlocked("1.1.1.1", "a@x.in")).isTrue();
        limiter.reset("a@x.in");
        assertThat(limiter.isBlocked("1.1.1.1", "a@x.in")).isFalse();
    }
}
