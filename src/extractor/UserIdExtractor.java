package extractor;

import model.Request;

public class UserIdExtractor implements KeyExtractor {
    @Override
    public String extractKey(Request req) {
        return "USER:" + req.getUserId();
    }
}
