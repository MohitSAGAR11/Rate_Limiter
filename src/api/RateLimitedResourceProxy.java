package api;

import engine.RateLimiterEngine;
import model.Request;
import model.Response;

public class RateLimitedResourceProxy implements RemoteResourceAPI {
    private final RemoteResourceAPI realResource;
    private final RateLimiterEngine engine;

    public RateLimitedResourceProxy(RemoteResourceAPI realResource, RateLimiterEngine engine) {
        this.realResource = realResource;
        this.engine = engine;
    }

    @Override
    public Response execute(Request req) {
        if (engine.isAllowed(req)) {
            return realResource.execute(req);
        } else {
            return new Response(429, "Too Many Requests - Rate limit exceeded");
        }
    }

}
