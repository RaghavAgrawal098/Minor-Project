package com.kyro.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

@Service
public class RateLimiterService {

    @Value("${kyro.rate-limiting.enabled:true}")
    private boolean enabled;

    @Value("${kyro.rate-limiting.login-ip:60}")
    private int loginIpLimit;

    @Value("${kyro.rate-limiting.login-account:5}")
    private int loginAccountLimit;

    @Value("${kyro.rate-limiting.register-ip:30}")
    private int registerIpLimit;

    private final ConcurrentHashMap<String, ConcurrentLinkedQueue<Long>> requestCounts = new ConcurrentHashMap<>();

    public boolean isAllowed(String key, int maxRequests, long windowSeconds) {
        if (!enabled) {
            return true;
        }
        long now = Instant.now().getEpochSecond();
        long windowStart = now - windowSeconds;

        ConcurrentLinkedQueue<Long> queue = requestCounts.computeIfAbsent(key, k -> new ConcurrentLinkedQueue<>());

        // Evict expired entries
        while (!queue.isEmpty() && queue.peek() < windowStart) {
            queue.poll();
        }

        if (queue.size() >= maxRequests) {
            return false;
        }

        queue.add(now);
        return true;
    }

    public boolean allowLoginIp(String ip) {
        return isAllowed("login_ip:" + ip, loginIpLimit, 60);
    }

    public boolean allowLoginAccount(String ip, String email) {
        String key = "login_account:" + ip + "|" + (email != null ? email.trim().toLowerCase() : "");
        return isAllowed(key, loginAccountLimit, 60);
    }

    public boolean allowRegisterIp(String ip) {
        return isAllowed("register_ip:" + ip, registerIpLimit, 3600);
    }

    public void reset() {
        requestCounts.clear();
    }
}
