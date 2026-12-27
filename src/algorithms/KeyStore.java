package algorithms;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/** Per-key limiter state. Updates to one key are atomic; different keys do not share a lock by design. */
final class KeyStore<S> {
    /** The state to keep for a key and the answer for the current request. */
    record Step<S>(S state, boolean allowed) { }

    interface Update<S> {
        /** @param state the key's current state, or null if it has none */
        Step<S> apply(S state, long now);
    }

    private final ConcurrentHashMap<String, S> states = new ConcurrentHashMap<>();
    private final LongSupplier clock;

    KeyStore(LongSupplier clock) {
        this.clock = clock;
    }

    boolean update(String key, Update<S> update) {
        boolean[] allowed = new boolean[1];
        states.compute(key, (k, state) -> {
            // Read the clock inside, so requests for one key see time in order.
            Step<S> step = update.apply(state, clock.getAsLong());
            allowed[0] = step.allowed();
            return step.state();
        });
        return allowed[0];
    }

    static long windowNanos(int maxReq, int windowSec) {
        if (maxReq < 0 || windowSec <= 0) {
            throw new IllegalArgumentException(
                    "need maxReq >= 0 and windowSec > 0, got " + maxReq + " and " + windowSec);
        }
        return TimeUnit.SECONDS.toNanos(windowSec);
    }
}
