package com.ratelimiter.core;

/**
 * Core interface that all rate limiting algorithms must implement.
 * Follows Interface Segregation Principle - only essential operations.
 */
public interface RateLimiter {

    /**
     * Check if a request is allowed and increment counter if yes.
     * Thread-safe atomic operation.
     *
     * @param key the rate limiting key (e.g., customerId, apiKey)
     * @return true if request is allowed, false if rate limit exceeded
     */
    boolean tryAcquire(String key);

    /**
     * Check if a request would be allowed without consuming quota.
     * Useful for peeking ahead without side effects.
     *
     * @param key the rate limiting key
     * @return true if request would be allowed
     */
    boolean isAllowed(String key);

    /**
     * Get current usage count for a key.
     *
     * @param key the rate limiting key
     * @return current count of requests in the window
     */
    long getCurrentCount(String key);

    /**
     * Get remaining quota for a key.
     *
     * @param key the rate limiting key
     * @return remaining requests allowed in current window
     */
    long getRemainingCount(String key);

    /**
     * Reset rate limit for a specific key.
     *
     * @param key the rate limiting key
     */
    void reset(String key);

    /**
     * Get the algorithm type for identification.
     *
     * @return the algorithm type
     */
    AlgorithmType getAlgorithmType();
}
