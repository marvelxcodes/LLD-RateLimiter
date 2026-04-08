package com.ratelimiter.algorithm;

import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimitResult;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.storage.RateLimitStore;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Sliding Window Counter Algorithm.
 *
 * Improves upon Fixed Window by using weighted combination of current
 * and previous window counts to approximate a true sliding window.
 *
 * Formula: effectiveCount = prevCount * overlapRatio + currentCount
 * where overlapRatio = (windowSize - elapsedInCurrentWindow) / windowSize
 *
 * Thread-safe using AtomicLong and synchronized blocks.
 * Time complexity: O(1) for all operations.
 * Space complexity: O(N) where N = number of unique keys.
 *
 * Trade-off vs Fixed Window:
 * - More accurate rate limiting (no boundary burst issue)
 * - Slightly more computation per request
 * - Still allows up to 2x burst at window boundaries (inherent to counter-based approaches)
 */
public class SlidingWindowRateLimiter implements RateLimiter {

    private final RateLimitConfig config;
    private final RateLimitStore<SlidingWindowCounter> store;

    /**
     * Holds counters for current and previous windows.
     */
    private static class SlidingWindowCounter {
        volatile long currentWindowStart;
        volatile long previousWindowStart;
        final AtomicLong currentCount;
        final AtomicLong previousCount;

        SlidingWindowCounter(long windowStart, long windowSize) {
            this.currentWindowStart = windowStart;
            this.previousWindowStart = windowStart - windowSize;
            this.currentCount = new AtomicLong(0);
            this.previousCount = new AtomicLong(0);
        }
    }

    public SlidingWindowRateLimiter(RateLimitConfig config) {
        this.config = config;
        this.store = new RateLimitStore<>();
    }

    @Override
    public boolean tryAcquire(String key) {
        RateLimitResult result = tryAcquireWithResult(key);
        return result.isAllowed();
    }

    @Override
    public boolean isAllowed(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();

        SlidingWindowCounter counter = store.get(compositeKey);
        if (counter == null) {
            return true;
        }

        synchronized (counter) {
            updateWindows(counter, now);
            return getEffectiveCount(counter) < config.getLimit();
        }
    }

    @Override
    public long getCurrentCount(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();

        SlidingWindowCounter counter = store.get(compositeKey);
        if (counter == null) {
            return 0;
        }

        synchronized (counter) {
            updateWindows(counter, now);
            return Math.round(getEffectiveCount(counter));
        }
    }

    @Override
    public long getRemainingCount(String key) {
        long effective = getCurrentCount(key);
        return Math.max(0, config.getLimit() - effective);
    }

    @Override
    public void reset(String key) {
        store.remove(config.buildKey(key));
    }

    @Override
    public AlgorithmType getAlgorithmType() {
        return AlgorithmType.SLIDING_WINDOW;
    }

    /**
     * Extended tryAcquire that returns detailed result.
     */
    public RateLimitResult tryAcquireWithResult(String key) {
        String compositeKey = config.buildKey(key);
        long now = System.currentTimeMillis();
        long windowStart = getWindowStart(now);

        SlidingWindowCounter counter = store.computeIfAbsent(
                compositeKey, k -> new SlidingWindowCounter(windowStart, config.getWindowInMillis()));

        synchronized (counter) {
            updateWindows(counter, now);

            double effectiveCount = getEffectiveCount(counter);

            if (effectiveCount < config.getLimit()) {
                counter.currentCount.incrementAndGet();
                long newEffective = (long) Math.ceil(getEffectiveCount(counter));
                long remaining = config.getLimit() - newEffective;
                return RateLimitResult.allowed(newEffective, remaining,
                        config.getLimit(), config.getWindowInMillis());
            } else {
                long retryAfter = config.getWindowInMillis() - (now - counter.currentWindowStart);
                return RateLimitResult.denied((long) effectiveCount, config.getLimit(),
                        config.getWindowInMillis(), retryAfter);
            }
        }
    }

    /**
     * Update window counters based on current time.
     * Shifts windows forward when needed.
     */
    private void updateWindows(SlidingWindowCounter counter, long now) {
        long currentWindowStart = getWindowStart(now);
        long windowSize = config.getWindowInMillis();

        if (currentWindowStart > counter.currentWindowStart) {
            // Check if we moved exactly one window or multiple windows
            if (currentWindowStart == counter.currentWindowStart + windowSize) {
                // Moved exactly one window: current becomes previous
                counter.previousWindowStart = counter.currentWindowStart;
                counter.previousCount.set(counter.currentCount.get());
            } else {
                // Skipped multiple windows: previous window is empty
                counter.previousWindowStart = currentWindowStart - windowSize;
                counter.previousCount.set(0);
            }
            counter.currentWindowStart = currentWindowStart;
            counter.currentCount.set(0);
        }
    }

    /**
     * Calculate effective count using weighted average of previous and current windows.
     * This approximates a true sliding window.
     */
    private double getEffectiveCount(SlidingWindowCounter counter) {
        long now = System.currentTimeMillis();
        long elapsedInWindow = now - counter.currentWindowStart;
        long windowSize = config.getWindowInMillis();

        // Overlap ratio: how much of the previous window overlaps with our sliding window
        double overlapRatio = Math.max(0, (double) (windowSize - elapsedInWindow) / windowSize);

        double previousWeighted = counter.previousCount.get() * overlapRatio;
        return previousWeighted + counter.currentCount.get();
    }

    /**
     * Calculate the start of the current window aligned to epoch boundaries.
     */
    private long getWindowStart(long now) {
        return now - (now % config.getWindowInMillis());
    }
}
