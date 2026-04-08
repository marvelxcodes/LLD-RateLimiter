package com.ratelimiter.storage;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * Thread-safe in-memory storage for rate limiting counters.
 * Uses ConcurrentHashMap for O(1) operations and atomic updates.
 * Generic value type to support different algorithm storage needs.
 */
public class RateLimitStore<T> {
    private final ConcurrentHashMap<String, T> store;

    public RateLimitStore() {
        this.store = new ConcurrentHashMap<>();
    }

    /**
     * Get or compute a value atomically.
     */
    public T computeIfAbsent(String key, Function<String, T> mappingFunction) {
        return store.computeIfAbsent(key, mappingFunction);
    }

    /**
     * Get current value or null if not present.
     */
    public T get(String key) {
        return store.get(key);
    }

    /**
     * Remove a key from the store.
     */
    public T remove(String key) {
        return store.remove(key);
    }

    /**
     * Clear all entries from the store.
     */
    public void clear() {
        store.clear();
    }

    /**
     * Get the number of entries in the store.
     */
    public int size() {
        return store.size();
    }

    /**
     * Create a new AtomicLong counter initialized to 0.
     */
    public static AtomicLong newCounter() {
        return new AtomicLong(0);
    }
}
