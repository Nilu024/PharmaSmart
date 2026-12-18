package com.pharmasmart.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Sliding-window failed-login limiter by IP and username. In-memory: per instance, resets on restart. */
@Component
public class LoginRateLimiter {
    private final int maxFailures;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();

    public LoginRateLimiter(@Value("${pharmasmart.security.login-max-failures:5}") int maxFailures,
                            @Value("${pharmasmart.security.login-window-minutes:15}") int windowMinutes, Clock businessClock) {
        this.maxFailures = maxFailures;
        this.window = Duration.ofMinutes(windowMinutes);
        this.clock = businessClock;
    }

    public boolean isBlocked(String ip, String username) {
        return count("ip:" + ip) >= maxFailures * 4 || count("user:" + norm(username)) >= maxFailures;
    }

    public void recordFailure(String ip, String username) { add("ip:" + ip); add("user:" + norm(username)); }

    public void reset(String username) { failures.remove("user:" + norm(username)); }

    private int count(String key) {
        Deque<Instant> q = failures.get(key);
        if (q == null) { return 0; }
        synchronized (q) { prune(q); return q.size(); }
    }

    private void add(String key) {
        Deque<Instant> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) { prune(q); q.addLast(clock.instant()); }
    }

    private void prune(Deque<Instant> q) {
        Instant cutoff = clock.instant().minus(window);
        while (!q.isEmpty() && q.peekFirst().isBefore(cutoff)) { q.removeFirst(); }
    }

    private static String norm(String u) { return u == null ? "" : u.trim().toLowerCase(); }
}
