import algorithms.RateLimitAlgorithm;
import algorithms.SlidingWindowAlgorithm;
import algorithms.TokenBucketAlgorithm;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Plain-Java tests: run main, exit code is non-zero if anything fails. Time is faked. */
public class RateLimiterTest {
    private static final long SECOND = 1_000_000_000L;
    private static int passed;
    private static int failed;

    public static void main(String[] args) {
        test("token bucket refills continuously", RateLimiterTest::bucketRefills);
        test("token bucket never exceeds its capacity", RateLimiterTest::bucketIsCapped);
        test("token bucket allows exactly the limit across threads",
                () -> exactLimit(new TokenBucketAlgorithm(() -> 0L)));
        test("sliding window frees requests as they expire", RateLimiterTest::windowExpires);
        test("sliding window allows exactly the limit across threads",
                () -> exactLimit(new SlidingWindowAlgorithm(() -> 0L)));

        System.out.println(passed + " passed, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static void bucketRefills() {
        AtomicLong now = new AtomicLong();
        RateLimitAlgorithm bucket = new TokenBucketAlgorithm(now::get);
        check(allowed(bucket, "a", 10, 10, 20) == 10, "initial burst should be 10");
        now.addAndGet(SECOND - 1);
        check(!bucket.isAllowed("a", 10, 10), "token arrived early");
        now.addAndGet(1);
        check(allowed(bucket, "a", 10, 10, 20) == 1, "one token per second expected");
        now.addAndGet(5 * SECOND / 2);
        check(allowed(bucket, "a", 10, 10, 20) == 2, "2.5s should give 2 whole tokens");
        now.addAndGet(SECOND / 2);
        check(allowed(bucket, "a", 10, 10, 20) == 1, "the half token was lost");
    }

    private static void bucketIsCapped() {
        AtomicLong now = new AtomicLong(-5 * SECOND); // nanoTime may be negative
        RateLimitAlgorithm bucket = new TokenBucketAlgorithm(now::get);
        check(allowed(bucket, "a", 3, 1, 10) == 3, "initial burst should be 3");
        now.addAndGet(3600 * SECOND);
        check(allowed(bucket, "a", 3, 1, 10) == 3, "refill must stop at capacity");
        check(!bucket.isAllowed("b", 0, 1), "a limit of 0 allows nothing");
    }

    private static void windowExpires() {
        AtomicLong now = new AtomicLong();
        RateLimitAlgorithm window = new SlidingWindowAlgorithm(now::get);
        check(window.isAllowed("a", 2, 10), "first");
        now.set(4 * SECOND);
        check(window.isAllowed("a", 2, 10), "second");
        check(!window.isAllowed("a", 2, 10), "third is over the limit");
        now.set(10 * SECOND);
        check(!window.isAllowed("a", 2, 10), "a request still counts at exactly the window");
        now.addAndGet(1);
        check(allowed(window, "a", 2, 10, 5) == 1, "only the first request has expired");
        check(!window.isAllowed("b", 0, 1), "a limit of 0 allows nothing");
    }

    // 16 threads over 50 keys at a frozen instant: each key must get exactly the limit.
    private static void exactLimit(RateLimitAlgorithm algorithm) throws Exception {
        int limit = 200;
        for (int round = 0; round < 5; round++) {
            String prefix = "r" + round + "-";
            AtomicInteger total = new AtomicInteger();
            ExecutorService pool = Executors.newFixedThreadPool(16);
            CountDownLatch start = new CountDownLatch(1);
            try {
                List<Future<?>> futures = new ArrayList<>();
                for (int t = 0; t < 16; t++) {
                    futures.add(pool.submit(() -> {
                        start.await();
                        for (int i = 0; i < 20_000; i++) {
                            if (algorithm.isAllowed(prefix + i % 50, limit, 60)) total.incrementAndGet();
                        }
                        return null;
                    }));
                }
                start.countDown();
                for (Future<?> future : futures) future.get(60, TimeUnit.SECONDS);
            } finally {
                pool.shutdownNow();
            }
            check(total.get() == 50 * limit, "allowed " + total.get() + ", expected " + 50 * limit);
        }
    }

    private static int allowed(RateLimitAlgorithm algorithm, String key, int maxReq, int windowSec, int attempts) {
        int count = 0;
        for (int i = 0; i < attempts; i++) {
            if (algorithm.isAllowed(key, maxReq, windowSec)) count++;
        }
        return count;
    }

    private interface Body {
        void run() throws Exception;
    }

    private static void test(String name, Body body) {
        try {
            body.run();
            passed++;
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + name + ": " + t);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
