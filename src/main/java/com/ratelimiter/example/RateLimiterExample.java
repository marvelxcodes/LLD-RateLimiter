package com.ratelimiter.example;

import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimitResult;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.factory.RateLimiterFactory;

/**
 * Demonstrates the complete rate limiting system in action.
 *
 * Shows:
 * 1. How to configure rate limiters
 * 2. How to switch algorithms without changing business logic
 * 3. Real-world usage pattern for external resource calls
 * 4. Per-tenant rate limiting
 */
public class RateLimiterExample {

    public static void main(String[] args) {
        System.out.println("=== Pluggable Rate Limiting System Demo ===\n");

        // Example 1: Basic usage with Fixed Window
        demonstrateFixedWindow();

        // Example 2: Basic usage with Sliding Window
        demonstrateSlidingWindow();

        // Example 3: Switch algorithms without changing business logic
        demonstrateAlgorithmSwitching();

        // Example 4: Per-tenant rate limiting
        demonstratePerTenantLimiting();

        // Example 5: Real-world external API call pattern
        demonstrateExternalApiCallPattern();
    }

    /**
     * Example 1: Fixed Window Counter
     * Shows basic rate limiting with fixed windows.
     */
    private static void demonstrateFixedWindow() {
        System.out.println("--- Example 1: Fixed Window Counter ---");

        // Configure: 5 requests per 10 seconds
        RateLimitConfig config = RateLimitConfig.builder()
                .limit(5)
                .windowInMillis(10_000)
                .keyPrefix("fixed")
                .build();

        RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.FIXED_WINDOW, config);

        simulateRequests(limiter, "user-T1", 7);

        System.out.println();
    }

    /**
     * Example 2: Sliding Window Counter
     * Shows sliding window behavior.
     */
    private static void demonstrateSlidingWindow() {
        System.out.println("--- Example 2: Sliding Window Counter ---");

        RateLimitConfig config = RateLimitConfig.builder()
                .limit(5)
                .windowInMillis(10_000)
                .keyPrefix("sliding")
                .build();

        RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);

        simulateRequests(limiter, "user-T1", 7);

        System.out.println();
    }

    /**
     * Example 3: Algorithm Switching
     * Demonstrates how callers can switch algorithms without
     * changing any business logic - just change the AlgorithmType.
     */
    private static void demonstrateAlgorithmSwitching() {
        System.out.println("--- Example 3: Algorithm Switching ---");

        RateLimitConfig config = RateLimitConfig.perMinute(5);

        // Start with Fixed Window
        System.out.println("Using FIXED_WINDOW algorithm:");
        RateLimiter fixedLimiter = RateLimiterFactory.create(AlgorithmType.FIXED_WINDOW, config);
        processBusinessRequest(fixedLimiter, "tenant-1", "fetch-user-data");

        // Switch to Sliding Window - business logic unchanged!
        System.out.println("\nSwitching to SLIDING_WINDOW algorithm:");
        RateLimiter slidingLimiter = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);
        processBusinessRequest(slidingLimiter, "tenant-1", "fetch-user-data");

        System.out.println("\nNotice: Business logic code didn't change at all!");
        System.out.println("Only the AlgorithmType parameter changed.\n");
    }

    /**
     * Example 4: Per-Tenant Rate Limiting
     * Shows how different tenants get independent rate limits.
     */
    private static void demonstratePerTenantLimiting() {
        System.out.println("--- Example 4: Per-Tenant Rate Limiting ---");

        RateLimitConfig config = RateLimitConfig.builder()
                .limit(3)
                .windowInMillis(60_000)
                .keyPrefix("tenant")
                .build();

        RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.FIXED_WINDOW, config);

        // Tenant A uses their quota
        System.out.println("Tenant A requests:");
        for (int i = 0; i < 4; i++) {
            boolean allowed = limiter.tryAcquire("tenant-A");
            System.out.printf("  Request %d: %s%n", i + 1, allowed ? "ALLOWED" : "DENIED");
        }

        // Tenant B has their own independent quota
        System.out.println("\nTenant B requests (independent quota):");
        for (int i = 0; i < 4; i++) {
            boolean allowed = limiter.tryAcquire("tenant-B");
            System.out.printf("  Request %d: %s%n", i + 1, allowed ? "ALLOWED" : "DENIED");
        }

        System.out.println();
    }

    /**
     * Example 5: Real-World External API Call Pattern
     * Shows the complete flow: business logic -> check if external call needed -> rate limit -> call or deny.
     */
    private static void demonstrateExternalApiCallPattern() {
        System.out.println("--- Example 5: Real-World External API Call Pattern ---");

        RateLimitConfig config = RateLimitConfig.perMinute(5);
        RateLimiter rateLimiter = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);

        // Simulate multiple client requests
        String[] clientRequests = {
                "needs-external-call",
                "no-external-call",
                "needs-external-call",
                "needs-external-call",
                "no-external-call",
                "needs-external-call",
                "needs-external-call",
                "needs-external-call",
                "needs-external-call"
        };

        for (int i = 0; i < clientRequests.length; i++) {
            String requestType = clientRequests[i];
            System.out.printf("Client Request %d: %s%n", i + 1, requestType);

            // Step 1: Business logic runs first
            boolean needsExternalCall = requestType.equals("needs-external-call");

            if (!needsExternalCall) {
                System.out.println("  -> Business logic handled internally, no external call needed");
                continue;
            }

            // Step 2: Consult rate limiter before external call
            RateLimitResult result = checkRateLimit(rateLimiter, "customer-123");

            if (result.isAllowed()) {
                // Step 3: Make the external API call
                callExternalApi();
                System.out.println("  -> External API called successfully");
                System.out.printf("  -> Remaining quota: %d%n", result.getRemainingCount());
            } else {
                // Step 4: Handle rate limit exceeded
                System.out.printf("  -> EXTERNAL CALL DENIED. Retry after %dms%n",
                        result.getRetryAfterMillis());
            }
            System.out.println();
        }
    }

    /**
     * Helper: Simulates a burst of requests and shows results.
     */
    private static void simulateRequests(RateLimiter limiter, String key, int count) {
        for (int i = 0; i < count; i++) {
            boolean allowed = limiter.tryAcquire(key);
            long remaining = limiter.getRemainingCount(key);
            System.out.printf("Request %d: %s (remaining: %d)%n",
                    i + 1, allowed ? "ALLOWED" : "DENIED", remaining);
        }
    }

    /**
     * Business logic processor - unchanged regardless of algorithm.
     */
    private static void processBusinessRequest(RateLimiter limiter, String tenant, String operation) {
        System.out.printf("Processing request for tenant=%s, operation=%s%n", tenant, operation);

        // Business logic decides if external call is needed
        boolean needsExternalCall = true;

        if (needsExternalCall) {
            if (limiter.tryAcquire(tenant)) {
                System.out.println("  -> External call ALLOWED");
            } else {
                System.out.println("  -> External call DENIED (rate limit exceeded)");
            }
        }
    }

    /**
     * Check rate limit and return detailed result.
     */
    private static RateLimitResult checkRateLimit(RateLimiter limiter, String key) {
        // Cast to get detailed result (algorithms expose their specific methods)
        if (limiter instanceof com.ratelimiter.algorithm.FixedWindowRateLimiter fixed) {
            return fixed.tryAcquireWithResult(key);
        } else if (limiter instanceof com.ratelimiter.algorithm.SlidingWindowRateLimiter sliding) {
            return sliding.tryAcquireWithResult(key);
        }
        // Fallback to simple boolean check
        boolean allowed = limiter.tryAcquire(key);
        return allowed ?
                RateLimitResult.allowed(limiter.getCurrentCount(key),
                        limiter.getRemainingCount(key), 5, 60000) :
                RateLimitResult.denied(limiter.getCurrentCount(key), 5, 60000, 0);
    }

    /**
     * Simulates calling an external paid API.
     */
    private static void callExternalApi() {
        // In real code: externalHttpClient.get("https://api.provider.com/data")
        System.out.print("  [Calling external API...] ");
    }
}
