package com.ratelimiter;

import com.ratelimiter.algorithm.FixedWindowRateLimiter;
import com.ratelimiter.algorithm.SlidingWindowRateLimiter;
import com.ratelimiter.config.RateLimitConfig;
import com.ratelimiter.core.AlgorithmType;
import com.ratelimiter.core.RateLimitResult;
import com.ratelimiter.core.RateLimiter;
import com.ratelimiter.factory.RateLimiterFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Comprehensive tests for the rate limiting system.
 * Covers functional correctness, thread-safety, and algorithm behavior.
 */
class RateLimiterTest {

    private RateLimitConfig config;

    @BeforeEach
    void setUp() {
        config = RateLimitConfig.builder()
                .limit(5)
                .windowInMillis(1000)
                .keyPrefix("test")
                .build();
    }

    @Nested
    @DisplayName("Fixed Window Rate Limiter Tests")
    class FixedWindowTests {

        @Test
        @DisplayName("Should allow requests within limit")
        void shouldAllowWithinLimit() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                assertTrue(limiter.tryAcquire("user1"), "Request " + (i + 1) + " should be allowed");
            }
        }

        @Test
        @DisplayName("Should deny requests exceeding limit")
        void shouldDenyExceedingLimit() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"), "6th request should be denied");
        }

        @Test
        @DisplayName("Should track different keys independently")
        void shouldTrackKeysIndependently() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"));
            assertTrue(limiter.tryAcquire("user2"), "Different key should not be affected");
        }

        @Test
        @DisplayName("Should reset counter for specific key")
        void shouldResetKey() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"));
            limiter.reset("user1");
            assertTrue(limiter.tryAcquire("user1"), "Should be allowed after reset");
        }

        @Test
        @DisplayName("Should return correct remaining count")
        void shouldReturnRemainingCount() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            assertEquals(5, limiter.getRemainingCount("user1"));
            limiter.tryAcquire("user1");
            assertEquals(4, limiter.getRemainingCount("user1"));
        }

        @Test
        @DisplayName("Should return correct current count")
        void shouldReturnCurrentCount() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            assertEquals(0, limiter.getCurrentCount("user1"));
            limiter.tryAcquire("user1");
            limiter.tryAcquire("user1");
            assertEquals(2, limiter.getCurrentCount("user1"));
        }

        @Test
        @DisplayName("Should return correct algorithm type")
        void shouldReturnCorrectAlgorithmType() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            assertEquals(AlgorithmType.FIXED_WINDOW, limiter.getAlgorithmType());
        }

        @Test
        @DisplayName("isAllowed should not consume quota")
        void isAllowedShouldNotConsumeQuota() {
            RateLimiter limiter = new FixedWindowRateLimiter(config);

            for (int i = 0; i < 10; i++) {
                assertTrue(limiter.isAllowed("user1"));
            }
            assertEquals(0, limiter.getCurrentCount("user1"));
        }
    }

    @Nested
    @DisplayName("Sliding Window Rate Limiter Tests")
    class SlidingWindowTests {

        @Test
        @DisplayName("Should allow requests within limit")
        void shouldAllowWithinLimit() {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                assertTrue(limiter.tryAcquire("user1"), "Request " + (i + 1) + " should be allowed");
            }
        }

        @Test
        @DisplayName("Should deny requests exceeding limit")
        void shouldDenyExceedingLimit() {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"), "6th request should be denied");
        }

        @Test
        @DisplayName("Should track different keys independently")
        void shouldTrackKeysIndependently() {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"));
            assertTrue(limiter.tryAcquire("user2"), "Different key should not be affected");
        }

        @Test
        @DisplayName("Should reset counter for specific key")
        void shouldResetKey() {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);

            for (int i = 0; i < 5; i++) {
                limiter.tryAcquire("user1");
            }

            assertFalse(limiter.tryAcquire("user1"));
            limiter.reset("user1");
            assertTrue(limiter.tryAcquire("user1"), "Should be allowed after reset");
        }

        @Test
        @DisplayName("Should return correct algorithm type")
        void shouldReturnCorrectAlgorithmType() {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            assertEquals(AlgorithmType.SLIDING_WINDOW, limiter.getAlgorithmType());
        }
    }

    @Nested
    @DisplayName("Factory Tests")
    class FactoryTests {

        @Test
        @DisplayName("Should create Fixed Window limiter")
        void shouldCreateFixedWindow() {
            RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.FIXED_WINDOW, config);
            assertNotNull(limiter);
            assertEquals(AlgorithmType.FIXED_WINDOW, limiter.getAlgorithmType());
        }

        @Test
        @DisplayName("Should create Sliding Window limiter")
        void shouldCreateSlidingWindow() {
            RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);
            assertNotNull(limiter);
            assertEquals(AlgorithmType.SLIDING_WINDOW, limiter.getAlgorithmType());
        }

        @Test
        @DisplayName("Should throw for unsupported algorithm")
        void shouldThrowForUnsupported() {
            assertThrows(IllegalArgumentException.class, () ->
                    RateLimiterFactory.create(AlgorithmType.TOKEN_BUCKET, config));
        }

        @Test
        @DisplayName("Should support registration of new algorithms")
        void shouldSupportRegistration() {
            assertTrue(RateLimiterFactory.isSupported(AlgorithmType.FIXED_WINDOW));
            assertTrue(RateLimiterFactory.isSupported(AlgorithmType.SLIDING_WINDOW));
            assertFalse(RateLimiterFactory.isSupported(AlgorithmType.TOKEN_BUCKET));
        }
    }

    @Nested
    @DisplayName("Thread Safety Tests")
    class ThreadSafetyTests {

        @Test
        @DisplayName("Fixed Window should be thread-safe under concurrent access")
        void fixedWindowThreadSafety() throws InterruptedException {
            RateLimiter limiter = new FixedWindowRateLimiter(config);
            int threadCount = 10;
            int requestsPerThread = 10;
            CountDownLatch latch = new CountDownLatch(threadCount);
            AtomicInteger allowedCount = new AtomicInteger(0);

            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        for (int j = 0; j < requestsPerThread; j++) {
                            if (limiter.tryAcquire("concurrent-user")) {
                                allowedCount.incrementAndGet();
                            }
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            assertTrue(latch.await(5, TimeUnit.SECONDS));
            executor.shutdown();

            // Should allow exactly 5 requests (the limit)
            assertEquals(5, allowedCount.get(),
                    "Exactly 5 requests should be allowed under concurrency");
        }

        @Test
        @DisplayName("Sliding Window should be thread-safe under concurrent access")
        void slidingWindowThreadSafety() throws InterruptedException {
            RateLimiter limiter = new SlidingWindowRateLimiter(config);
            int threadCount = 10;
            int requestsPerThread = 10;
            CountDownLatch latch = new CountDownLatch(threadCount);
            AtomicInteger allowedCount = new AtomicInteger(0);

            ExecutorService executor = Executors.newFixedThreadPool(threadCount);
            for (int i = 0; i < threadCount; i++) {
                executor.submit(() -> {
                    try {
                        for (int j = 0; j < requestsPerThread; j++) {
                            if (limiter.tryAcquire("concurrent-user")) {
                                allowedCount.incrementAndGet();
                            }
                        }
                    } finally {
                        latch.countDown();
                    }
                });
            }

            assertTrue(latch.await(5, TimeUnit.SECONDS));
            executor.shutdown();

            assertEquals(5, allowedCount.get(),
                    "Exactly 5 requests should be allowed under concurrency");
        }
    }

    @Nested
    @DisplayName("Configuration Tests")
    class ConfigTests {

        @Test
        @DisplayName("Should reject invalid limit")
        void shouldRejectInvalidLimit() {
            assertThrows(IllegalArgumentException.class, () ->
                    RateLimitConfig.builder().limit(0).windowInMillis(1000).build());
        }

        @Test
        @DisplayName("Should reject invalid window")
        void shouldRejectInvalidWindow() {
            assertThrows(IllegalArgumentException.class, () ->
                    RateLimitConfig.builder().limit(10).windowInMillis(0).build());
        }

        @Test
        @DisplayName("Should create per-minute config")
        void shouldCreatePerMinuteConfig() {
            RateLimitConfig perMinute = RateLimitConfig.perMinute(100);
            assertEquals(100, perMinute.getLimit());
            assertEquals(60000, perMinute.getWindowInMillis());
        }

        @Test
        @DisplayName("Should create per-hour config")
        void shouldCreatePerHourConfig() {
            RateLimitConfig perHour = RateLimitConfig.perHour(1000);
            assertEquals(1000, perHour.getLimit());
            assertEquals(3600000, perHour.getWindowInMillis());
        }

        @Test
        @DisplayName("Should build composite keys")
        void shouldBuildCompositeKeys() {
            RateLimitConfig configWithPrefix = RateLimitConfig.builder()
                    .limit(10)
                    .windowInMillis(1000)
                    .keyPrefix("api")
                    .build();
            assertEquals("api:user123", configWithPrefix.buildKey("user123"));
        }
    }

    @Nested
    @DisplayName("RateLimitResult Tests")
    class ResultTests {

        @Test
        @DisplayName("Should create allowed result")
        void shouldCreateAllowedResult() {
            RateLimitResult result = RateLimitResult.allowed(3, 2, 5, 60000);
            assertTrue(result.isAllowed());
            assertEquals(3, result.getCurrentCount());
            assertEquals(2, result.getRemainingCount());
            assertEquals(5, result.getLimit());
            assertEquals(0, result.getRetryAfterMillis());
        }

        @Test
        @DisplayName("Should create denied result")
        void shouldCreateDeniedResult() {
            RateLimitResult result = RateLimitResult.denied(5, 5, 60000, 30000);
            assertFalse(result.isAllowed());
            assertEquals(5, result.getCurrentCount());
            assertEquals(0, result.getRemainingCount());
            assertEquals(5, result.getLimit());
            assertEquals(30000, result.getRetryAfterMillis());
        }

        @Test
        @DisplayName("Should have meaningful toString")
        void shouldHaveMeaningfulToString() {
            RateLimitResult allowed = RateLimitResult.allowed(3, 2, 5, 60000);
            assertTrue(allowed.toString().contains("ALLOWED"));

            RateLimitResult denied = RateLimitResult.denied(5, 5, 60000, 30000);
            assertTrue(denied.toString().contains("DENIED"));
        }
    }
}
