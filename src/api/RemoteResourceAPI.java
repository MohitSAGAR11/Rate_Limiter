package api;

import model.Request;
import model.Response;

public interface RemoteResourceAPI {
    Response execute(Request req);
}
