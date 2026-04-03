package algorithms;

public interface RateLimitAlgorithm {
    boolean isAllowed(String key, int maxReq, int windowSec);
}
