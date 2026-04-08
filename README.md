# Pluggable Rate Limiting System

## Overview

A production-ready, thread-safe rate limiting system designed to control access to **paid external resources**. The system applies rate limiting only when an external API call is actually needed, not on every incoming client request.

---

## Architecture

```
com.ratelimiter
├── core/                          # Core abstractions
│   ├── RateLimiter.java           # Interface all algorithms implement
│   ├── AlgorithmType.java         # Enum of supported algorithms
│   └── RateLimitResult.java       # Detailed rate limiting decision
├── algorithm/                     # Algorithm implementations
│   ├── FixedWindowRateLimiter.java
│   └── SlidingWindowRateLimiter.java
├── config/
│   └── RateLimitConfig.java       # Immutable configuration with Builder
├── factory/
│   └── RateLimiterFactory.java    # Factory for algorithm creation
├── storage/
│   └── RateLimitStore.java        # Thread-safe in-memory store
└── example/
    └── RateLimiterExample.java    # Complete usage demonstration
```

---

## Design Decisions

### 1. Strategy Pattern for Algorithms
- **Decision**: `RateLimiter` interface with multiple implementations
- **Why**: Follows Open/Closed Principle - add new algorithms without modifying existing code
- **Benefit**: Caller switches algorithms by changing one parameter (`AlgorithmType`)

### 2. Factory Pattern with Registration
- **Decision**: `RateLimiterFactory` with dynamic algorithm registration
- **Why**: Centralizes creation logic, enables runtime extension
- **Benefit**: Third parties can register custom algorithms without touching factory code

### 3. Immutable Configuration
- **Decision**: `RateLimitConfig` with Builder pattern
- **Why**: Thread-safe by default, prevents accidental mutation
- **Benefit**: Clear, fluent API for construction with validation

### 4. Composite Keys
- **Decision**: Config builds keys as `prefix:identifier`
- **Why**: Supports multi-tenancy, per-customer, per-API-key scenarios
- **Benefit**: Single rate limiter instance handles multiple independent keys

### 5. Thread-Safe Storage
- **Decision**: `ConcurrentHashMap` + `AtomicLong` + `synchronized` blocks
- **Why**: Lock-free reads, atomic updates, minimal contention
- **Benefit**: O(1) time complexity, safe under high concurrency

### 6. Detailed Result Objects
- **Decision**: `RateLimitResult` with count, remaining, retry-after info
- **Why**: Callers need context for logging, headers, graceful degradation
- **Benefit**: Single call returns everything needed for HTTP 429 responses

### 7. Separation of Concerns
- **Decision**: Rate limiting only checked when external call is needed
- **Why**: Business requirement - not all requests consume quota
- **Benefit**: Efficient resource usage, accurate billing

---

## Algorithm Trade-offs

### Fixed Window Counter

**How it works**: Divides time into fixed windows (e.g., 0:00-1:00, 1:00-2:00). Each window has an independent counter.

**Pros**:
- ✅ **Simple implementation** - Easy to understand and debug
- ✅ **Memory efficient** - One counter per key
- ✅ **Fast operations** - O(1) time, minimal computation
- ✅ **Predictable reset** - Windows align to epoch boundaries

**Cons**:
- ❌ **Boundary burst problem** - Allows up to 2x traffic at window edges
  - Example: If limit is 100/min, requests at 0:59 and 1:01 both count in different windows
  - Actual traffic in that 2-minute span could be 200 requests
- ❌ **Sudden resets** - All counters reset simultaneously, causing traffic spikes
- ❌ **No smoothing** - Doesn't account for request distribution within window

**Best for**: High-throughput systems where simplicity matters more than precision, or when external API has hard per-minute limits anyway.

---

### Sliding Window Counter

**How it works**: Uses weighted average of current and previous window counts to approximate a true sliding window.

**Formula**:
```
effectiveCount = previousCount × overlapRatio + currentCount
overlapRatio = (windowSize - elapsedInCurrentWindow) / windowSize
```

**Example**:
- Window size: 60 seconds
- Current time: 15 seconds into new window
- Previous window count: 80
- Current window count: 30
- Overlap ratio: (60 - 15) / 60 = 0.75
- Effective count: 80 × 0.75 + 30 = 90

**Pros**:
- ✅ **No boundary burst** - Smoothly transitions between windows
- ✅ **More accurate** - Better reflects actual recent traffic
- ✅ **Graceful degradation** - Previous window's influence fades over time
- ✅ **Still O(1)** - No per-request timestamp storage

**Cons**:
- ❌ **Approximation** - Not a true sliding window (that would require storing all timestamps)
- ❌ **Slightly more complex** - Needs two counters and weighted calculation
- ❌ **Still allows burst** - Up to ~1.5x limit at window boundaries (better than 2x, but not perfect)
- ❌ **More memory** - Two counters per key instead of one

**Best for**: Systems where rate limiting accuracy matters, paid APIs with strict quotas, or when you need smoother traffic patterns.

---

### Comparison Table

| Aspect | Fixed Window | Sliding Window |
|--------|-------------|----------------|
| **Accuracy** | Low (boundary issues) | Medium-High (weighted approximation) |
| **Memory** | 1 counter/key | 2 counters/key |
| **CPU** | Minimal | Slightly higher (weighted calc) |
| **Max Burst** | 2x limit | ~1.5x limit |
| **Complexity** | Simple | Moderate |
| **Thread Safety** | Yes | Yes |
| **Use Case** | High-throughput, simple limits | Paid APIs, strict quotas |

---

## How to Add a New Algorithm

1. **Add enum value** in `AlgorithmType.java`:
```java
TOKEN_BUCKET,
```

2. **Implement `RateLimiter` interface**:
```java
public class TokenBucketRateLimiter implements RateLimiter {
    // Implementation
}
```

3. **Register in factory** (optional - can be done at runtime):
```java
static {
    ALGORITHM_CREATORS.put(AlgorithmType.TOKEN_BUCKET, TokenBucketRateLimiter::new);
}
```

4. **Use it**:
```java
RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.TOKEN_BUCKET, config);
```

**No other code changes needed** - this is the Open/Closed Principle in action.

---

## Usage Example

```java
// 1. Configure rate limit
RateLimitConfig config = RateLimitConfig.perMinute(100);

// 2. Choose algorithm
RateLimiter limiter = RateLimiterFactory.create(AlgorithmType.SLIDING_WINDOW, config);

// 3. In your service layer
public Response handleRequest(Request req) {
    // Business logic first
    Result result = businessLogic.process(req);

    // Only rate limit if external call needed
    if (result.needsExternalCall()) {
        if (limiter.tryAcquire(req.getCustomerId())) {
            externalApi.call(result.getData());
            return Response.success();
        } else {
            return Response.rateLimited("Try again later");
        }
    }

    return Response.success(result);
}
```

---

## Running the Code

### Build and Test
```bash
mvn clean test
```

### Run Example
```bash
mvn compile exec:java -Dexec.mainClass="com.ratelimiter.example.RateLimiterExample"
```

---

## Thread Safety Guarantees

- **Atomic operations**: `AtomicLong` for counter increments
- **Concurrent access**: `ConcurrentHashMap` for key storage
- **Window transitions**: `synchronized` blocks for atomic window resets
- **Immutable config**: `RateLimitConfig` is thread-safe by design
- **No shared mutable state**: Each key has independent counters

---

## Future Extensions

1. **Distributed Rate Limiting**: Replace `RateLimitStore` with Redis/Memcached backend
2. **Token Bucket**: For burst allowance with steady-state limiting
3. **Leaky Bucket**: For smooth, constant-rate output
4. **Sliding Log**: Perfect accuracy with timestamp storage
5. **Hierarchical Limits**: Global + per-tenant + per-user limits
6. **Metrics Integration**: Export counters to Prometheus/Datadog
7. **Dynamic Config**: Hot-reload rate limits from database/config server
