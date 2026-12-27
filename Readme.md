# ⚡ Rate Limiter — Plug-and-Play LLD Implementation

> A rate limiter in plain Java. It sits in front of a service as a **proxy** and answers `429 Too Many Requests` when a caller goes over a limit. The algorithm can be swapped, and so can the way callers are identified.

---

## 🗂️ Table of Contents

- [Overview](#overview)
- [Architecture](#architecture)
- [File Structure](#file-structure)
- [Class Diagram](#class-diagram)
- [Core Design Patterns](#core-design-patterns)
- [How It Works](#how-it-works)
- [Algorithms](#algorithms)
- [Usage](#usage)
- [Build and Test](#build-and-test)
- [Extensibility](#extensibility)
- [Known Limits](#known-limits)

---

## Overview

This project is a **Low-Level Design (LLD)** of a rate limiter that runs inside one Java process. It intercepts incoming requests through a **Proxy**, checks them against a list of **Rules**, and allows or blocks each one. The service behind the proxy does not change.

| Feature | Detail |
|---|---|
| **Architecture** | Proxy Pattern |
| **Algorithm Support** | Sliding Window, Token Bucket (pluggable) |
| **Key Extraction** | IP Address, User ID (pluggable) |
| **Several Rules at Once** | A request has to pass all of them, for example one limit per IP and one per user |
| **Parallel Requests** | The limit holds when many threads call at the same time |
| **Memory** | Keys that have been idle for a full window are removed |
| **Response on Block** | `429 Too Many Requests` |
| **Response on Allow** | The real resource's own response (`200 OK` in the demo) |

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
        +trackedKeys() int
    }

    class TokenBucketAlgorithm {
        -fullAt: KeyStore~Long~
        +isAllowed(key: String, maxReq: int, windowSec: int) boolean
        +trackedKeys() int
    }

    class KeyStore {
        -entries: ConcurrentHashMap
        -lastSweep: AtomicLong
        update(key: String, window: long, update: Update) boolean
        size() int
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
    SlidingWindowAlgorithm *-- "1" KeyStore : keeps state in
    TokenBucketAlgorithm *-- "1" KeyStore : keeps state in
```

---

## Core Design Patterns

### 🛡️ Proxy Pattern
`RateLimitedResourceProxy` implements `RemoteResourceAPI` and wraps another `RemoteResourceAPI`, here `ActualRemoteResource`. The caller uses the same interface with or without the proxy, and the real service does not know about the limits.

```
Client → RemoteResourceAPI (interface)
              ├── RateLimitedResourceProxy  ← talks to engine
              └── ActualRemoteResource      ← real logic lives here
```

### 🔀 Strategy Pattern
`RateLimitAlgorithm` is an interface. Swap `SlidingWindowAlgorithm` for `TokenBucketAlgorithm` (or your own version) by passing a different one to the rule. Nothing else changes. `KeyExtractor` works the same way.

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
3. Engine checks the RateLimitRules in order and stops at the first one that fails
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

**A request that a later rule rejects still counts for the rules before it.** This is by design: the engine does not take back a count. For example, rule 1 allows 5 requests a minute per IP and rule 2 allows 1 a minute per user. A user who sends 5 requests gets one `200` and four `429`, but all five count for the IP. The next user on that IP is then blocked too.

The order of the rules matters for this. Rules after the one that fails are not checked, so they count nothing. In the example, putting the rule per user first lets the next user through.

Neither algorithm counts a request that it rejects itself. With a single rule, retrying does not make a block last longer.

---

## Algorithms

Both algorithms get two numbers from the rule: `maxReq`, the number of requests allowed, and `windowSec`, the length of the window in seconds. A `maxReq` of `0` blocks every request. A negative `maxReq` or a `windowSec` below 1 throws an `IllegalArgumentException` on the first request, not when the rule is created.

### 🪟 Sliding Window
Maintains a queue of timestamps for each key. On every request, expired timestamps (outside the window) are evicted, then the count is checked against the limit.

- **Pros:** High precision, no boundary burst problem
- **Cons:** Higher memory usage (stores one timestamp per allowed request, up to `maxReq` per key)
- **Best for:** APIs that need a strict limit in any window

### 🪣 Token Bucket
Each key gets a bucket of `maxReq` tokens that refills continuously at `maxReq / windowSec` tokens per second, never above `maxReq`. Every allowed request takes one token; if the bucket is empty, the request is rejected.

- **Pros:** Naturally handles bursts
- **Cons:** Looser than a sliding window: a full burst plus the refill can admit up to about twice `maxReq` within one window
- **Best for:** APIs that should tolerate short traffic spikes

### Concurrency and memory
Both algorithms are safe to call from many threads. Checking and counting a request is one atomic step per key, so parallel requests cannot slip past the limit. There is no global lock.

A key that has not been requested for longer than its window is removed by a sweep that runs during a later request, at most once per window. `trackedKeys()` returns how many keys are in memory.

Give each rule its own algorithm instance if two rules could produce the same key, for example 10 per second and 100 per minute, both by IP. With one shared instance the two rules mix their counts and the limits are wrong.

---

## Usage

Two rules in front of the demo service:

```java
import algorithms.*;
import api.*;
import engine.*;
import extractor.*;
import model.*;
import java.util.List;

// 100 requests per minute per IP, and 10 per second per user
RateLimiterEngine engine = new RateLimiterEngine(List.of(
    new RateLimitRule(new IpExtractor(), new SlidingWindowAlgorithm(), 100, 60),
    new RateLimitRule(new UserIdExtractor(), new TokenBucketAlgorithm(), 10, 1)
));

// Put the proxy in front of the real service
RemoteResourceAPI api = new RateLimitedResourceProxy(new ActualRemoteResource(), engine);

System.out.println(api.execute(new Request("192.168.1.1", "user_123", "/api/data")));
// Response{code=200, body='Success: Data from remote server for /api/data'}
```

`ActualRemoteResource` is a stand-in that returns a fixed text. To protect your own service, implement `RemoteResourceAPI` and pass that to the proxy.

---

## Build and Test

Plain Java 21, no build tool and no dependencies. From the repository root:

```bash
# Tests
javac -d out/test -sourcepath src test/*.java
java -cp out/test RateLimiterTest

# Demo
javac -d out/main -sourcepath src src/Main.java
java -cp out/main Main
```

The tests cover token refill, window expiry, exact limits across threads, removal of idle keys, and bad limits. They pass a fake clock to the algorithm constructors, so they never sleep. The exit code is non-zero if a test fails.

The demo sends three requests from one IP with a limit of 2 per 10 seconds. The first two get `200` and the third gets `429`.

---

## Extensibility

You can add your own key extractor and your own algorithm. The two classes below are examples and are not in the repository.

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

## Known Limits

- **One process:** counts are kept in memory. Each process enforces its own limits, and a restart clears them.
- **No server:** `Request` and `Response` are plain Java classes. There is no HTTP code, and the limiter trusts the IP and user ID it is given.
- **No retry hint:** a `429` does not say when the caller can try again or how many requests are left.
- **Missing user IDs share one limit:** every request without a user ID gets the key `USER:null`.
- **Earlier rules keep their count** when a later rule rejects a request. See [How It Works](#how-it-works).

---

*Built as a Low-Level Design exercise demonstrating clean architecture, SOLID principles, and extensible systems design.*