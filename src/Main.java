import algorithms.RateLimitAlgorithm;
import algorithms.SlidingWindowAlgorithm;
import api.ActualRemoteResource;
import api.RateLimitedResourceProxy;
import api.RemoteResourceAPI;
import engine.RateLimitRule;
import engine.RateLimiterEngine;
import extractor.IpExtractor;
import model.Request;

import java.util.Arrays;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        // 1. Setup Algorithm and Rules
        RateLimitAlgorithm algo = new SlidingWindowAlgorithm();
        RateLimitRule ipRule = new RateLimitRule(new IpExtractor(), algo, 2, 10); // 2 req per 10s

        // 2. Setup Engine
        RateLimiterEngine engine = new RateLimiterEngine(List.of(ipRule));

        // 3. Setup Proxy
        RemoteResourceAPI api = new RateLimitedResourceProxy(new ActualRemoteResource(), engine);

        // 4. Test
        Request req = new Request("192.168.1.1", "user_123", "/api/data");

        System.out.println(api.execute(req)); // 200 OK
        System.out.println(api.execute(req)); // 200 OK
        System.out.println(api.execute(req)); // 429 Too Many Requests
    }
}