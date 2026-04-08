package com.ratelimiter.factory;

import com.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.ratelimiter.algorithm.SlidingWindowRateLimiter;
import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimiter;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Factory for creating RateLimiter instances.
 * Follows Factory pattern and Open/Closed Principle.
 *
 * To add a new algorithm:
 * 1. Implement RateLimiter interface
 * 2. Add AlgorithmType enum value
 * 3. Register the creator function in ALGORITHM_CREATORS map
 *
 * No other code changes needed - demonstrates Open/Closed Principle.
 */
public class RateLimiterFactory {

    private static final Map<AlgorithmType, Function<RateLimitConfig, RateLimiter>> ALGORITHM_CREATORS =
            new ConcurrentHashMap<>();

    static {
        // Register built-in algorithms
        ALGORITHM_CREATORS.put(AlgorithmType.FIXED_WINDOW, FixedWindowRateLimiter::new);
        ALGORITHM_CREATORS.put(AlgorithmType.SLIDING_WINDOW, SlidingWindowRateLimiter::new);
    }

    /**
     * Create a rate limiter instance for the specified algorithm.
     *
     * @param algorithmType the algorithm to use
     * @param config        the configuration
     * @return a RateLimiter instance
     * @throws IllegalArgumentException if algorithm is not supported
     */
    public static RateLimiter create(AlgorithmType algorithmType, RateLimitConfig config) {
        Function<RateLimitConfig, RateLimiter> creator = ALGORITHM_CREATORS.get(algorithmType);
        if (creator == null) {
            throw new IllegalArgumentException("Unsupported algorithm: " + algorithmType);
        }
        return creator.apply(config);
    }

    /**
     * Register a new algorithm creator at runtime.
     * Enables dynamic extension without modifying factory code.
     *
     * @param algorithmType the algorithm type
     * @param creator       function to create the rate limiter
     */
    public static void registerAlgorithm(AlgorithmType algorithmType,
                                         Function<RateLimitConfig, RateLimiter> creator) {
        ALGORITHM_CREATORS.put(algorithmType, creator);
    }

    /**
     * Check if an algorithm type is supported.
     */
    public static boolean isSupported(AlgorithmType algorithmType) {
        return ALGORITHM_CREATORS.containsKey(algorithmType);
    }
}
