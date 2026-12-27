package algorithms;

import java.util.function.LongSupplier;

/**
 * A bucket of maxReq tokens refilling at maxReq per windowSec.
 * Each key stores only the time at which its bucket will be full again, so refill is
 * worked out lazily, in whole nanoseconds, with no background thread.
 */
public class TokenBucketAlgorithm implements RateLimitAlgorithm{
    private final KeyStore<Long> fullAt;

    public TokenBucketAlgorithm() { this(System::nanoTime); }

    /** @param clock monotonic time in nanoseconds */
    public TokenBucketAlgorithm(LongSupplier clock) {
        this.fullAt = new KeyStore<>(clock);
    }

    /** Number of keys currently held in memory. */
    public int trackedKeys() {
        return fullAt.size();
    }

    @Override
    public boolean isAllowed(String key, int maxReq, int windowSec) {
        long window = KeyStore.windowNanos(maxReq, windowSec);
        if (maxReq == 0) return false;
        long perToken = Math.max(1, window / maxReq);
        long capacity = perToken * maxReq;

        return fullAt.update(key, window, (previous, now) -> {
            // Compare by difference: nanoTime values may be negative or wrap.
            long base = previous != null && previous - now > 0 ? previous : now;
            long next = base + perToken;
            boolean allowed = next - now <= capacity;
            return new KeyStore.Step<>(allowed ? next : base, allowed);
        });
    }
}
