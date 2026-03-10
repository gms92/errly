package io.errortracker;

public class RequestContext {

    private String endpoint;
    private String httpMethod;
    private int statusCode;

    public RequestContext(String endpoint, String httpMethod, int statusCode) {
        this.endpoint = endpoint;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
    }

    public String getEndpoint() { return endpoint; }
    public String getHttpMethod() { return httpMethod; }
    public int getStatusCode() { return statusCode; }
}
