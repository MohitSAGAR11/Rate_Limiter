package engine;

import model.Request;

import java.util.List;

public class RateLimiterEngine {
    private final List<RateLimitRule> rules;

    public RateLimiterEngine(List<RateLimitRule> rules) {
        this.rules = rules;
    }

    public boolean isAllowed(Request req) {
        for (RateLimitRule rule : rules) {
            if (!rule.evaluate(req)) {
                return false;
            }
        }
        return true;
    }
}
