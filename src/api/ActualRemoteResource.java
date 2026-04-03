package api;

import model.Request;
import model.Response;

public class ActualRemoteResource implements RemoteResourceAPI {
    @Override
    public Response execute(Request req) {
        return new Response(200 , "Success: Data from remote server for " + req.getEndpoint());
    }
}
