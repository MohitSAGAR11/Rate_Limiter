package algorithms;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * Per-key limiter state. Updates are atomic per key, with no global lock.
 * A key not requested for longer than its window has no history left that matters,
 * so it is removed by a sweep that runs on a request thread at most once per window.
 */
final class KeyStore<S> {
    /** The state to keep for a key and the answer for the current request. */
    record Step<S>(S state, boolean allowed) { }

    interface Update<S> {
        /** @param state the key's current state, or null if it has none */
        Step<S> apply(S state, long now);
    }

    private record Entry<S>(S state, long lastSeen, long window) {
        boolean idleAt(long now) {
            return now - lastSeen > window;
        }
    }

    private final ConcurrentHashMap<String, Entry<S>> entries = new ConcurrentHashMap<>();
    private final LongSupplier clock;
    private final AtomicLong lastSweep;

    KeyStore(LongSupplier clock) {
        this.clock = clock;
        this.lastSweep = new AtomicLong(clock.getAsLong());
    }

    boolean update(String key, long window, Update<S> update) {
        sweepIfDue(window);
        boolean[] allowed = new boolean[1];
        entries.compute(key, (k, entry) -> {
            // Read the clock inside, so requests for one key see time in order.
            long now = clock.getAsLong();
            Step<S> step = update.apply(entry == null ? null : entry.state(), now);
            allowed[0] = step.allowed();
            return new Entry<>(step.state(), now, window);
        });
        return allowed[0];
    }

    int size() {
        return entries.size();
    }

    private void sweepIfDue(long window) {
        long now = clock.getAsLong();
        long last = lastSweep.get();
        if (now - last < window || !lastSweep.compareAndSet(last, now)) return;
        // removeIf only removes an entry that has not been replaced since it was tested.
        entries.values().removeIf(entry -> entry.idleAt(now));
    }

    static long windowNanos(int maxReq, int windowSec) {
        if (maxReq < 0 || windowSec <= 0) {
            throw new IllegalArgumentException(
                    "need maxReq >= 0 and windowSec > 0, got " + maxReq + " and " + windowSec);
        }
        return TimeUnit.SECONDS.toNanos(windowSec);
    }
}
