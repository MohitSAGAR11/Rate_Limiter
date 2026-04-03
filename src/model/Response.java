package model;

public class Response {
    private final int statusCode;
    private final String body;

    public Response(int statusCode, String body) {
        this.statusCode = statusCode;
        this.body = body;
    }

    @Override
    public String toString() {
        return "Response{code=" + statusCode + ", body='" + body + "'}";
    }
}