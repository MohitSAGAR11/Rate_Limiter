package extractor;

import model.Request;

public class IpExtractor implements KeyExtractor {

    @Override
    public String extractKey(Request req) {
        return "IP:" + req.getIp();
    }
}
