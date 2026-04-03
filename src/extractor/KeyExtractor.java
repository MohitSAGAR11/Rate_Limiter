package extractor;

import model.Request;

public interface KeyExtractor {
    String extractKey(Request req);
}
