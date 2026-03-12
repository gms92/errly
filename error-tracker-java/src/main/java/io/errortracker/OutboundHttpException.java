package io.errortracker;

public class OutboundHttpException extends RuntimeException {

    private final String url;
    private final String httpMethod;
    private final Integer statusCode;

    public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
        super("HTTP call failed - " + httpMethod + " " + url, cause);
        this.url = url;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
    }

    public String getUrl() { return url; }
    public String getHttpMethod() { return httpMethod; }
    public Integer getStatusCode() { return statusCode; }
}
