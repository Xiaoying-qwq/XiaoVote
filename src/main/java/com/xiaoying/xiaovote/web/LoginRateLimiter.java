package com.xiaoying.xiaovote.web;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LoginRateLimiter {

    private static final int MAX_FAILURES = 5;
    private static final long WINDOW_MILLIS = 5 * 60_000L;
    private static final long BLOCK_MILLIS = 5 * 60_000L;

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public boolean isBlocked(String ip) {
        Attempt attempt = attempts.get(ip);
        if (attempt == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (attempt.blockedUntil > now) {
            return true;
        }
        if (now - attempt.windowStart > WINDOW_MILLIS) {
            attempts.remove(ip);
        }
        return false;
    }

    public void recordFailure(String ip) {
        long now = System.currentTimeMillis();
        attempts.compute(ip, (key, old) -> {
            if (old == null || now - old.windowStart > WINDOW_MILLIS) {
                return new Attempt(1, now, 0);
            }
            int failures = old.failures + 1;
            long blockedUntil = failures >= MAX_FAILURES ? now + BLOCK_MILLIS : old.blockedUntil;
            return new Attempt(failures, old.windowStart, blockedUntil);
        });
    }

    public void reset(String ip) {
        attempts.remove(ip);
    }

    private static final class Attempt {
        private final int failures;
        private final long windowStart;
        private final long blockedUntil;

        private Attempt(int failures, long windowStart, long blockedUntil) {
            this.failures = failures;
            this.windowStart = windowStart;
            this.blockedUntil = blockedUntil;
        }
    }
}
