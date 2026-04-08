package com.ratelimiter.core;

/**
 * Result object containing detailed information about a rate limiting decision.
 * Follows Information Expert pattern - caller gets all context needed.
 */
public class RateLimitResult {
    private final boolean allowed;
    private final long currentCount;
    private final long remainingCount;
    private final long limit;
    private final long windowInMillis;
    private final long retryAfterMillis;

    private RateLimitResult(boolean allowed, long currentCount, long remainingCount,
                            long limit, long windowInMillis, long retryAfterMillis) {
        this.allowed = allowed;
        this.currentCount = currentCount;
        this.remainingCount = remainingCount;
        this.limit = limit;
        this.windowInMillis = windowInMillis;
        this.retryAfterMillis = retryAfterMillis;
    }

    public static RateLimitResult allowed(long currentCount, long remainingCount,
                                          long limit, long windowInMillis) {
        return new RateLimitResult(true, currentCount, remainingCount, limit, windowInMillis, 0);
    }

    public static RateLimitResult denied(long currentCount, long limit,
                                         long windowInMillis, long retryAfterMillis) {
        return new RateLimitResult(false, currentCount, 0, limit, windowInMillis, retryAfterMillis);
    }

    public boolean isAllowed() { return allowed; }
    public long getCurrentCount() { return currentCount; }
    public long getRemainingCount() { return remainingCount; }
    public long getLimit() { return limit; }
    public long getWindowInMillis() { return windowInMillis; }
    public long getRetryAfterMillis() { return retryAfterMillis; }

    @Override
    public String toString() {
        if (allowed) {
            return String.format("ALLOWED: %d/%d used, %d remaining",
                    currentCount, limit, remainingCount);
        } else {
            return String.format("DENIED: %d/%d used, retry after %dms",
                    currentCount, limit, retryAfterMillis);
        }
    }
}
