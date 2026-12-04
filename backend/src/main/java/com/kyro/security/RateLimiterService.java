package com.kyro.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sliding-window in-memory rate limiter. NOTE: state is per JVM. KYRO runs as a single Render instance,
 * so this is sufficient; with more than one instance it must move to Postgres/Redis (see HANDOFF.md).
 */
@Service
public class RateLimiterService {

    public enum Bucket {
        LOGIN_IP(60, 60), LOGIN_ACCOUNT(10, 60), REGISTER_IP(20, 3600), PASSWORD_RESET_IP(10, 3600),
        PASSWORD_RESET_ACCOUNT(3, 3600), VERIFY_RESEND(5, 3600), TWO_FACTOR(10, 300), JOIN_CODE(30, 300);

        final int limit;
        final long windowSeconds;

        Bucket(int limit, long windowSeconds) {
            this.limit = limit;
            this.windowSeconds = windowSeconds;
        }
    }

    private static final int MAX_KEYS = 50_000;

    private final boolean enabled;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    public RateLimiterService(@Value("${kyro.rate-limiting.enabled:true}") boolean enabled, Clock clock) {
        this.enabled = enabled;
        this.clock = clock;
    }

    public boolean allow(Bucket bucket, String key) {
        if (!enabled) return true;
        long now = clock.millis();
        long windowStart = now - bucket.windowSeconds * 1000;
        if (hits.size() > MAX_KEYS) evictExpired(now);
        Deque<Long> q = hits.computeIfAbsent(bucket.name() + ":" + (key == null ? "" : key.toLowerCase()), k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst() < windowStart) q.pollFirst();
            if (q.size() >= bucket.limit) return false;
            q.addLast(now);
            return true;
        }
    }

    private void evictExpired(long now) {
        hits.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                Long last = e.getValue().peekLast();
                return last == null || now - last > 3_600_000L;
            }
        });
    }

    public void reset() {
        hits.clear();
    }
}
