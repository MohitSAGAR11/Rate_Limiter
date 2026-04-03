package engine;

import algorithms.RateLimitAlgorithm;
import extractor.KeyExtractor;
import model.Request;

public class RateLimitRule {
    private final KeyExtractor extractor;
    private final RateLimitAlgorithm algorithm;
    private final int maxRequests;
    private final int windowTimeSeconds;

    public RateLimitRule(KeyExtractor extractor, RateLimitAlgorithm algorithm, int maxRequests, int windowTimeSeconds) {
        this.extractor = extractor;
        this.algorithm = algorithm;
        this.maxRequests = maxRequests;
        this.windowTimeSeconds = windowTimeSeconds;
    }

    public boolean evaluate(Request req) {
        String key = extractor.extractKey(req);
        return algorithm.isAllowed(key, maxRequests, windowTimeSeconds);
    }
}
