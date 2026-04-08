package com.ratelimiter;

import com.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.ratelimiter.algorithm.SlidingWindowRateLimiter;
import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimitResult;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.factory.RateLimiterFactory;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Standalone test runner that validates all rate limiter behaviors.
 * Runs without external test frameworks.
 */
public class TestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== Rate Limiter Test Suite ===\n");

        runFixedWindowTests();
        runSlidingWindowTests();
        runFactoryTests();
        runConfigTests();
        runResultTests();
        runThreadSafetyTests();

        System.out.println("\n=== Test Summary ===");
        System.out.printf("Passed: %d%n", passed);
        System.out.printf("Failed: %d%n", failed);
        System.out.printf("Total:  %d%n", passed + failed);

        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void runFixedWindowTests() {
        System.out.println("--- Fixed Window Tests ---");
        RateLimitConfig config = config5Per1Sec();

        test("allows within limit", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) {
                if (!limiter.tryAcquire("u1")) return "request " + (i+1) + " denied";
            }
            return null;
        });

        test("denies exceeding limit", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            return limiter.tryAcquire("u1") ? "6th request allowed" : null;
        });

        test("tracks keys independently", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            return limiter.tryAcquire("u2") ? null : "u2 denied after u1 exhausted";
        });

        test("reset restores quota", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            if (limiter.tryAcquire("u1")) return "should be denied";
            limiter.reset("u1");
            return limiter.tryAcquire("u1") ? null : "denied after reset";
        });

        test("remaining count correct", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            if (limiter.getRemainingCount("u1") != 5) return "initial not 5";
            limiter.tryAcquire("u1");
            return limiter.getRemainingCount("u1") == 4 ? null : "not 4 after 1";
        });

        test("current count correct", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            if (limiter.getCurrentCount("u1") != 0) return "initial not 0";
            limiter.tryAcquire("u1");
            limiter.tryAcquire("u1");
            return limiter.getCurrentCount("u1") == 2 ? null : "not 2 after 2";
        });

        test("algorithm type correct", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            return limiter.getAlgorithmType() == AlgorithmType.FIXED_WINDOW ? null : "wrong type";
        });

        test("isAllowed doesn't consume quota", () -> {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            for (int i = 0; i < 10; i++) limiter.isAllowed("u1");
            return limiter.getCurrentCount("u1") == 0 ? null : "quota consumed";
        });

        System.out.println();
    }

    private static void runSlidingWindowTests() {
        System.out.println("--- Sliding Window Tests ---");
        RateLimitConfig config = config5Per1Sec();

        test("allows within limit", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) {
                if (!limiter.tryAcquire("u1")) return "request " + (i+1) + " denied";
            }
            return null;
        });

        test("denies exceeding limit", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            return limiter.tryAcquire("u1") ? "6th request allowed" : null;
        });

        test("tracks keys independently", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            return limiter.tryAcquire("u2") ? null : "u2 denied";
        });

        test("reset restores quota", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            for (int i = 0; i < 5; i++) limiter.tryAcquire("u1");
            limiter.reset("u1");
            return limiter.tryAcquire("u1") ? null : "denied after reset";
        });

        test("algorithm type correct", () -> {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            return limiter.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW ? null : "wrong type";
        });

        System.out.println();
    }

    private static void runFactoryTests() {
        System.out.println("--- Factory Tests ---");
        RateLimitConfig config = config5Per1Sec();

        test("creates fixed window", () -> {
            RateLimiter l = RateLimiterFactory.create(AlgorithmType.FIXED_WINDOW, config);
            return l != null && l.getAlgorithmType() == AlgorithmType.FIXED_WINDOW ? null : "failed";
        });

        test("creates sliding window", () -> {
            RateLimiter l = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);
            return l != null && l.getAlgorithmType() == AlgorithmType.SLIDING_WINDOW ? null : "failed";
        });

        test("throws for unsupported", () -> {
            try {
                RateLimiterFactory.create(AlgorithmType.TOKEN_BUCKET, config);
                return "no exception";
            } catch (IllegalArgumentException e) {
                return null;
            }
        });

        test("supports registration", () -> {
            return RateLimiterFactory.isSupported(AlgorithmType.FIXED_WINDOW)
                    && !RateLimiterFactory.isSupported(AlgorithmType.TOKEN_BUCKET) ? null : "failed";
        });

        System.out.println();
    }

    private static void runConfigTests() {
        System.out.println("--- Config Tests ---");

        test("rejects zero limit", () -> {
            try {
                RateLimitConfig.builder().limit(0).windowInMillis(1000).build();
                return "no exception";
            } catch (IllegalArgumentException e) {
                return null;
            }
        });

        test("rejects zero window", () -> {
            try {
                RateLimitConfig.builder().limit(10).windowInMillis(0).build();
                return "no exception";
            } catch (IllegalArgumentException e) {
                return null;
            }
        });

        test("perMinute config correct", () -> {
            RateLimitConfig c = RateLimitConfig.perMinute(100);
            if (c.getLimit() != 100) return "limit wrong";
            return c.getWindowInMillis() == 60000 ? null : "window wrong";
        });

        test("perHour configs correct", () -> {
            RateLimitConfig c = RateLimitConfig.perHour(1000);
            if (c.getLimit() != 1000) return "limit wrong";
            return c.getWindowInMillis() == 3600000 ? null : "window wrong";
        });

        test("builds composite keys", () -> {
            RateLimitConfig c = RateLimitConfig.builder()
                    .limit(10).windowInMillis(1000).keyPrefix("api").build();
            return "api:user123".equals(c.buildKey("user123")) ? null : "key wrong: " + c.buildKey("user123");
        });

        System.out.println();
    }

    private static void runResultTests() {
        System.out.println("--- Result Tests ---");

        test("allowed result correct", () -> {
            RateLimitResult r = RateLimitResult.allowed(3, 2, 5, 60000);
            if (!r.isAllowed()) return "not allowed";
            if (r.getCurrentCount() != 3) return "count wrong";
            if (r.getRemainingCount() != 2) return "remaining wrong";
            return r.getRetryAfterMillis() == 0 ? null : "retry wrong";
        });

        test("denied result correct", () -> {
            RateLimitResult r = RateLimitResult.denied(5, 5, 60000, 30000);
            if (r.isAllowed()) return "allowed";
            if (r.getCurrentCount() != 5) return "count wrong";
            return r.getRetryAfterMillis() == 30000 ? null : "retry wrong";
        });

        test("toString meaningful", () -> {
            RateLimitResult a = RateLimitResult.allowed(3, 2, 5, 60000);
            RateLimitResult d = RateLimitResult.denied(5, 5, 60000, 30000);
            if (!a.toString().contains("ALLOWED")) return "allowed toString bad";
            return d.toString().contains("DENIED") ? null : "denied toString bad";
        });

        System.out.println();
    }

    private static void runThreadSafetyTests() {
        System.out.println("--- Thread Safety Tests ---");
        RateLimitConfig config = config5Per1Sec();

        test("fixed window thread-safe", () -> {
            return testConcurrency(new FixedWindowRateLimiter(config));
        });

        test("sliding window thread-safe", () -> {
            return testConcurrency(new SlidingWindowRateLimiter(config));
        });

        System.out.println();
    }

    private static String testConcurrency(RateLimiter limiter) {
        int threads = 10;
        int perThread = 10;
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger allowed = new AtomicInteger(0);

        ExecutorService exec = Executors.newFixedThreadPool(threads);
        for (int i = 0; i < threads; i++) {
            exec.submit(() -> {
                try {
                    for (int j = 0; j < perThread; j++) {
                        if (limiter.tryAcquire("concurrent")) allowed.incrementAndGet();
                    }
                } finally {
                    latch.countDown();
                }
            });
        }

        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            return "timeout";
        }
        exec.shutdown();

        return allowed.get() == 5 ? null : "allowed " + allowed.get() + " instead of 5";
    }

    // Helpers
    private static RateLimitConfig config5Per1Sec() {
        return RateLimitConfig.builder().limit(5).windowInMillis(1000).keyPrefix("test").build();
    }

    @FunctionalInterface
    interface TestFn { String run() throws Exception; }

    private static void test(String name, TestFn fn) {
        try {
            String err = fn.run();
            if (err == null) {
                System.out.printf("  ✓ %s%n", name);
                passed++;
            } else {
                System.out.printf("  ✗ %s: %s%n", name, err);
                failed++;
            }
        } catch (Exception e) {
            System.out.printf("  ✗ %s: %s%n", name, e.getMessage());
            failed++;
        }
    }
}
