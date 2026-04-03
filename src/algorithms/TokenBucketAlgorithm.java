package algorithms;

import api.RemoteResourceAPI;

import java.util.HashMap;
import java.util.Map;

public class TokenBucketAlgorithm implements RateLimitAlgorithm{
    private final Map<String, Integer> store = new HashMap<>();

    @Override
    public synchronized boolean isAllowed(String key, int maxReq, int windowSec) {
        int currentTokens = store.getOrDefault(key, maxReq);
        if (currentTokens > 0) {
            store.put(key, currentTokens - 1);
            return true;
        }
        return false;
    }
}
