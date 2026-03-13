package io.errortracker;

public class OutboundHttpException extends RuntimeException {

    private final String url;
    private final String httpMethod;
    private final Integer statusCode;
    private final String outboundBody;

    public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause) {
        this(httpMethod, url, statusCode, cause, null);
    }

    public OutboundHttpException(String httpMethod, String url, Integer statusCode, Throwable cause, String outboundBody) {
        super("HTTP call failed - " + httpMethod + " " + url, cause);
        this.url = url;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
        this.outboundBody = outboundBody;
    }

    public String getUrl() { return url; }
    public String getHttpMethod() { return httpMethod; }
    public Integer getStatusCode() { return statusCode; }
    public String getOutboundBody() { return outboundBody; }
}
