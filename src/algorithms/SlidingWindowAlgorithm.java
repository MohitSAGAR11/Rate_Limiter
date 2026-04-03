package algorithms;

import api.RemoteResourceAPI;

import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;

public class SlidingWindowAlgorithm implements RateLimitAlgorithm {
    private final Map<String , Deque<Long>> store = new HashMap<>();

    @Override
    public boolean isAllowed(String key, int maxReq, int windowSec) {
        long now = System.currentTimeMillis();
        long windowMillis = windowSec * 1000L;

        store.putIfAbsent(key, new LinkedList<>());
        Deque<Long> timestamps = store.get(key);

        while (!timestamps.isEmpty() && (now - timestamps.peekFirst() > windowMillis)) {
            timestamps.pollFirst();
        }

        if (timestamps.size() < maxReq) {
            timestamps.addLast(now);
            return true;
        }
        return false;
    }
}
