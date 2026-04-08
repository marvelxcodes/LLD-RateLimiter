package com.ratelimiter.config;

import java.util.concurrent.TimeUnit;

/**
 * Immutable configuration for a rate limiter instance.
 * Follows Builder pattern for clean construction and immutability.
 */
public final class RateLimitConfig {
    private final long limit;
    private final long windowInMillis;
    private final String keyPrefix;

    private RateLimitConfig(long limit, long windowInMillis, String keyPrefix) {
        if (limit <= 0) {
            throw new IllegalArgumentException("Limit must be positive");
        }
        if (windowInMillis <= 0) {
            throw new IllegalArgumentException("Window must be positive");
        }
        this.limit = limit;
        this.windowInMillis = windowInMillis;
        this.keyPrefix = keyPrefix != null ? keyPrefix : "";
    }

    public long getLimit() { return limit; }
    public long getWindowInMillis() { return windowInMillis; }
    public String getKeyPrefix() { return keyPrefix; }

    /**
     * Creates a composite key from prefix and identifier.
     */
    public String buildKey(String identifier) {
        return keyPrefix.isEmpty() ? identifier : keyPrefix + ":" + identifier;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long limit;
        private long windowInMillis;
        private String keyPrefix;

        private Builder() {}

        public Builder limit(long limit) {
            this.limit = limit;
            return this;
        }

        public Builder window(long duration, TimeUnit unit) {
            this.windowInMillis = unit.toMillis(duration);
            return this;
        }

        public Builder windowInMillis(long windowInMillis) {
            this.windowInMillis = windowInMillis;
            return this;
        }

        public Builder keyPrefix(String keyPrefix) {
            this.keyPrefix = keyPrefix;
            return this;
        }

        public RateLimitConfig build() {
            return new RateLimitConfig(limit, windowInMillis, keyPrefix);
        }
    }

    /**
     * Convenience factory methods for common configurations.
     */
    public static RateLimitConfig perMinute(long limit) {
        return builder().limit(limit).window(1, TimeUnit.MINUTES).build();
    }

    public static RateLimitConfig perHour(long limit) {
        return builder().limit(limit).window(1, TimeUnit.HOURS).build();
    }

    public static RateLimitConfig perSecond(long limit) {
        return builder().limit(limit).window(1, TimeUnit.SECONDS).build();
    }
}
