# ⚡ Rate Limiter — Plug-and-Play LLD Implementation

> A **proxy-based, algorithm-agnostic** rate limiting system built with clean design patterns. Drop it in front of any service and control traffic with surgical precision.

---

## 🗂️ Table of Contents

- [Overview](#overview)
- [Architecture](#architecture)
- [File Structure](#file-structure)
- [Class Diagram](#class-diagram)
- [Core Design Patterns](#core-design-patterns)
- [How It Works](#how-it-works)
- [Algorithms](#algorithms)
- [Build and Test](#build-and-test)
- [Extensibility](#extensibility)

---

## Overview

This project is a **Low-Level Design (LLD)** implementation of a production-grade Rate Limiter. It intercepts incoming requests through a **Proxy**, evaluates them against a set of configurable **Rules**, and makes a binary allow/block decision — all without touching the underlying service logic.

| Feature | Detail |
|---|---|
| **Architecture** | Proxy Pattern |
| **Algorithm Support** | Sliding Window, Token Bucket |
| **Key Extraction** | IP Address, User ID (pluggable) |
| **Response on Block** | `429 Too Many Requests` |
| **Response on Allow** | `200 OK` (delegates to real resource) |

---

## Architecture

```
┌────────────────────────────────────────────────────────────────┐
│                         Incoming Request                       │
└─────────────────────────────┬──────────────────────────────────┘
                              │
                              ▼
┌────────────────────────────────────────────────────────────────┐
│               RateLimitedResourceProxy (Gatekeeper)            │
│                                                                │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │                    RateLimiterEngine                     │  │
│  │                                                          │  │
│  │   Rule 1: IP → SlidingWindow (100 req / 60s)             │  │
│  │   Rule 2: UserID → TokenBucket (10 req / 1s)             │  │
│  │   Rule N: ...                                            │  │
│  └──────────────────────────────────────────────────────────┘  │
│                                                                │
│   ✅ Allowed → Delegate to ActualRemoteResource                │
│   ❌ Blocked → Return 429 Too Many Requests                    │
└────────────────────────────────────────────────────────────────┘
```

---

## File Structure

```
.
├── src/
│   ├── Main.java                           # 🚀 Demonstration entry point
│   ├── api/
│   │   ├── RemoteResourceAPI.java          # Interface: the resource contract
│   │   ├── ActualRemoteResource.java       # The real service implementation
│   │   └── RateLimitedResourceProxy.java   # 🛡️ The Gatekeeper (Proxy)
│   ├── model/
│   │   ├── Request.java                    # Incoming request data
│   │   └── Response.java                   # Outgoing response data
│   ├── engine/
│   │   ├── RateLimiterEngine.java          # Rule orchestrator
│   │   └── RateLimitRule.java              # Config for a specific limit
│   ├── extractor/
│   │   ├── KeyExtractor.java               # Interface: identify users/IPs
│   │   ├── IpExtractor.java                # Identifies by IP address
│   │   └── UserIdExtractor.java            # Identifies by User ID
│   └── algorithms/
│       ├── RateLimitAlgorithm.java         # Strategy interface
│       ├── KeyStore.java                   # Per-key state, idle key removal
│       ├── SlidingWindowAlgorithm.java     # Precision-based windowing
│       └── TokenBucketAlgorithm.java       # Burst-handling algorithm
└── test/
    └── RateLimiterTest.java
```

---

## Class Diagram

```mermaid
classDiagram
    class Request {
        -ip: String
        -userId: String
        -endpoint: String
    }

    class Response {
        -statusCode: int
        -body: String
    }

    class RemoteResourceAPI {
        <<interface>>
        +execute(req: Request) Response
    }

    class ActualRemoteResource {
        +execute(req: Request) Response
    }

    class RateLimitedResourceProxy {
        -realResource: RemoteResourceAPI
        -engine: RateLimiterEngine
        +execute(req: Request) Response
    }

    class RateLimiterEngine {
        -rules: List~RateLimitRule~
        +isAllowed(req: Request) boolean
    }

    class RateLimitRule {
        -extractor: KeyExtractor
        -algorithm: RateLimitAlgorithm
        -maxRequests: int
        -windowTimeSeconds: int
        +evaluate(req: Request) boolean
    }

    class KeyExtractor {
        <<interface>>
        +extractKey(req: Request) String
    }

    class IpExtractor {
        +extractKey(req: Request) String
    }

    class UserIdExtractor {
        +extractKey(req: Request) String
    }

    class RateLimitAlgorithm {
        <<interface>>
        +isAllowed(key: String, maxReq: int, windowSec: int) boolean
    }

    class SlidingWindowAlgorithm {
        -logs: KeyStore~Deque~Long~~
        +isAllowed(key: String, maxReq: int, windowSec: int) boolean
    }

    class TokenBucketAlgorithm {
        -fullAt: KeyStore~Long~
        +isAllowed(key: String, maxReq: int, windowSec: int) boolean
    }

    RemoteResourceAPI <|.. ActualRemoteResource
    RemoteResourceAPI <|.. RateLimitedResourceProxy
    RateLimitedResourceProxy o--> "1" RemoteResourceAPI : delegates
    RateLimitedResourceProxy o--> "1" RateLimiterEngine : consults
    RateLimiterEngine *-- "*" RateLimitRule : evaluates
    RateLimitRule "1" *-- "1" KeyExtractor : uses
    RateLimitRule "1" *-- "1" RateLimitAlgorithm : uses
    KeyExtractor <|.. IpExtractor
    KeyExtractor <|.. UserIdExtractor
    RateLimitAlgorithm <|.. SlidingWindowAlgorithm
    RateLimitAlgorithm <|.. TokenBucketAlgorithm
```

---

## Core Design Patterns

### 🛡️ Proxy Pattern
`RateLimitedResourceProxy` wraps `ActualRemoteResource` and implements the same `RemoteResourceAPI` interface. The caller never knows it's talking to a proxy — rate limiting is completely transparent and non-invasive to the real service.

```
Client → RemoteResourceAPI (interface)
              ├── RateLimitedResourceProxy  ← talks to engine
              └── ActualRemoteResource      ← real logic lives here
```

### 🔀 Strategy Pattern
`RateLimitAlgorithm` is an interface. Swap `SlidingWindowAlgorithm` for `TokenBucketAlgorithm` (or any custom implementation) by injecting a different strategy into the rule — zero code changes elsewhere.

### 🔬 Single Responsibility Principle
Each component does exactly one thing:

| Component | Responsibility |
|---|---|
| `KeyExtractor` | *Who* is making the request? |
| `RateLimitAlgorithm` | *How many* requests have they made? |
| `RateLimiterEngine` | *Are all rules* satisfied? |
| `RateLimitedResourceProxy` | *Gate* the request based on the engine's verdict |

---

## How It Works

```
1. Request arrives at RateLimitedResourceProxy.execute(req)
         │
         ▼
2. Proxy asks: engine.isAllowed(req)
         │
         ▼
3. Engine iterates through every registered RateLimitRule
         │
         ├─── Rule.evaluate(req)
         │         │
         │         ├── extractor.extractKey(req)  →  "IP:192.168.1.1"
         │         │                                       │
         │         └── algorithm.isAllowed(key, max, win) ◄┘
         │
         ▼
4a. ALL rules pass  →  Proxy calls realResource.execute(req)  →  200 OK
4b. ANY rule fails  →  Proxy short-circuits                   →  429 Too Many Requests
```

---

## Algorithms

### 🪟 Sliding Window
Maintains a queue of timestamps for each key. On every request, expired timestamps (outside the window) are evicted, then the count is checked against the limit.

- **Pros:** High precision, no boundary burst problem
- **Cons:** Higher memory usage (stores all timestamps)
- **Best for:** APIs requiring strict, uniform rate enforcement

### 🪣 Token Bucket
Each key gets a bucket of `maxReq` tokens that refills continuously at `maxReq / windowSec`, never above `maxReq`. Every request consumes one token; if the bucket is empty, the request is rejected.

- **Pros:** Naturally handles bursts
- **Cons:** Looser than a sliding window: a full burst plus the refill can admit up to about twice `maxReq` within one window
- **Best for:** APIs that should tolerate short traffic spikes

### Concurrency and memory
Both algorithms are safe to call from many threads and lock per key, not globally. A key that has not been requested for longer than its window is removed by a sweep that runs during a later request, at most once per window. Give each rule its own algorithm instance if two rules could produce the same key. State is in memory, so each process enforces its own limits.

---

## Build and Test

Plain Java 21, no build tool. From the repository root:

```bash
javac -d out/test -sourcepath src test/*.java
java -cp out/test RateLimiterTest

javac -d out/main -sourcepath src src/Main.java
java -cp out/main Main
```

Tests pass a fake clock to the algorithm constructors, so they never sleep.

---

## Extensibility

The system is designed for plug-and-play extension at every layer:

```java
// Add a new key extractor (e.g., by API key)
public class ApiKeyExtractor implements KeyExtractor {
    public String extractKey(Request req) {
        return "APIKEY:" + req.getApiKey(); // add getApiKey() to Request first
    }
}

// Add a new algorithm (e.g., Fixed Window)
public class FixedWindowAlgorithm implements RateLimitAlgorithm {
    public boolean isAllowed(String key, int maxReq, int windowSec) {
        // your implementation
    }
}

// Wire it into a rule
RateLimitRule rule = new RateLimitRule(
    new ApiKeyExtractor(),
    new FixedWindowAlgorithm(),
    500,   // maxRequests
    3600   // windowTimeSeconds (1 hour)
);
```

No existing limiter class needs to be modified. Just implement the interface and inject.

---

*Built as a Low-Level Design exercise demonstrating clean architecture, SOLID principles, and extensible systems design.*