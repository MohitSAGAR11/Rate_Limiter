package algorithms;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.LongSupplier;

/** At most maxReq requests in any span of windowSec, tracked as a log of timestamps per key. */
public class SlidingWindowAlgorithm implements RateLimitAlgorithm {
    // A key's deque is only touched inside KeyStore.update, which is atomic per key.
    private final KeyStore<Deque<Long>> logs;

    public SlidingWindowAlgorithm() { this(System::nanoTime); }

    /** @param clock monotonic time in nanoseconds */
    public SlidingWindowAlgorithm(LongSupplier clock) {
        this.logs = new KeyStore<>(clock);
    }

    /** Number of keys currently held in memory. */
    public int trackedKeys() {
        return logs.size();
    }

    @Override
    public boolean isAllowed(String key, int maxReq, int windowSec) {
        long window = KeyStore.windowNanos(maxReq, windowSec);
        if (maxReq == 0) return false;

        return logs.update(key, window, (previous, now) -> {
            Deque<Long> timestamps = previous != null ? previous : new ArrayDeque<>();
            while (!timestamps.isEmpty() && (now - timestamps.peekFirst() > window)) {
                timestamps.pollFirst();
            }

            boolean allowed = timestamps.size() < maxReq;
            if (allowed) {
                timestamps.addLast(now);
            }
            return new KeyStore.Step<>(timestamps, allowed);
        });
    }
}
