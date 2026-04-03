package model;

public class Request {
    private final String ip;
    private final String userId;
    private final String endpoint;

    public Request(String ip, String userId, String endpoint) {
        this.ip = ip;
        this.userId = userId;
        this.endpoint = endpoint;
    }

    public String getIp() {
        return ip;
    }

    public String getUserId() {
        return userId;
    }

    public String getEndpoint() {
        return endpoint;
    }
}