package com.ratelimiter.core;

/**
 * Enumeration of supported rate limiting algorithms.
 * Easy to extend when new algorithms are added.
 */
public enum AlgorithmType {
    FIXED_WINDOW,
    SLIDING_WINDOW,
    TOKEN_BUCKET,    // Future
    LEAKY_BUCKET,    // Future
    SLIDING_LOG      // Future
}
