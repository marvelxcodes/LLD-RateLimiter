package com.ratelimiter.algorithm;

import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimitResult;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.storage.RateLimitStore;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Fixed Window Counter Algorithm.
 *
 * Divides time into fixed windows and counts requests per window.
 * Simple and memory-efficient but has boundary burst issues.
 *
 * Thread-safe using AtomicLong and ConcurrentHashMap.
 * Time complexity: O(1) for all operations.
 * Space complexity: O(N) where N = number of unique keys.
 */
public class FixedWindowRateLimiter implements RateLimiter {

    private final RateLimitConfig config;
    private final RateLimitStore<WindowCounter> store;

    /**
     * Holds counter and window start timestamp together atomically.
     */
    private static class WindowCounter {
        volatile long windowStart;
        final AtomicLong count;

        WindowCounter(long windowStart) {
            this.windowStart = windowStart;
            this.count = new AtomicLong(0);
        }
    }

    public FixedWindowRateLimiter(RateLimitConfig config) {
        this.config = config;
        this.store = new RateLimitStore<>();
    }

    @Override
    public boolean tryAcquire(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();
        long windowStart = getWindowStart(now);

        WindowCounter counter = store.computeIfAbsent(compositeKey, k -> new WindowCounter(windowStart));

        // Reset counter if we're in a new window
        synchronized (counter) {
            if (now - counter.windowStart >= config.getWindowInMillis()) {
                counter.windowStart = windowStart;
                counter.count.set(0);
            }
        }

        long currentCount = counter.count.incrementAndGet();
        return currentCount <= config.getLimit();
    }

    @Override
    public boolean isAllowed(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();
        long windowStart = getWindowStart(now);

        WindowCounter counter = store.get(compositeKey);
        if (counter == null) {
            return true;
        }

        synchronized (counter) {
            if (now - counter.windowStart >= config.getWindowInMillis()) {
                return true;
            }
            return counter.count.get() < config.getLimit();
        }
    }

    @Override
    public long getCurrentCount(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();

        WindowCounter counter = store.get(compositeKey);
        if (counter == null) {
            return 0;
        }

        synchronized (counter) {
            if (now - counter.windowStart >= config.getWindowInMillis()) {
                return 0;
            }
            return counter.count.get();
        }
    }

    @Override
    public long getRemainingCount(String key) {
        long current = getCurrentCount(key);
        return Math.max(0, config.getLimit() - current);
    }

    @Override
    public void reset(String key) {
        store.remove(config.buildKey(key));
    }

    @Override
    public AlgorithmType getAlgorithmType() {
        return AlgorithmType.FIXED_WINDOW;
    }

    /**
     * Extended tryAcquire that returns detailed result.
     */
    public RateLimitResult tryAcquireWithResult(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();
        long windowStart = getWindowStart(now);

        WindowCounter counter = store.computeIfAbsent(compositeKey, k -> new WindowCounter(windowStart));

        synchronized (counter) {
            if (now - counter.windowStart >= config.getWindowInMillis()) {
                counter.windowStart = windowStart;
                counter.count.set(0);
            }

            long currentCount = counter.count.get();
            if (currentCount < config.getLimit()) {
                counter.count.incrementAndGet();
                long remaining = config.getLimit() - currentCount - 1;
                return RateLimitResult.allowed(currentCount + 1, remaining,
                        config.getLimit(), config.getWindowInMillis());
            } else {
                long retryAfter = config.getWindowInMillis() - (now - counter.windowStart);
                return RateLimitResult.denied(currentCount, config.getLimit(),
                        config.getWindowInMillis(), retryAfter);
            }
        }
    }

    /**
     * Calculate the start of the current window.
     * Aligns windows to epoch boundaries for consistency.
     */
    private long getWindowStart(long now) {
        return now - (now % config.getWindowInMillis());
    }
}
