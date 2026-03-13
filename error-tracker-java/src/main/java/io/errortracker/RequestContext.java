package io.errortracker;

public class RequestContext {

    private String endpoint;
    private String httpMethod;
    private int statusCode;
    private String outboundUrl;
    private String outboundMethod;
    private Integer outboundStatusCode;
    private String outboundBody;
    private String inboundBody;

    public RequestContext(String endpoint, String httpMethod, int statusCode) {
        this.endpoint = endpoint;
        this.httpMethod = httpMethod;
        this.statusCode = statusCode;
    }

    public String getEndpoint() { return endpoint; }
    public String getHttpMethod() { return httpMethod; }
    public int getStatusCode() { return statusCode; }
    public String getOutboundUrl() { return outboundUrl; }
    public void setOutboundUrl(String outboundUrl) { this.outboundUrl = outboundUrl; }
    public String getOutboundMethod() { return outboundMethod; }
    public void setOutboundMethod(String outboundMethod) { this.outboundMethod = outboundMethod; }
    public Integer getOutboundStatusCode() { return outboundStatusCode; }
    public void setOutboundStatusCode(Integer outboundStatusCode) { this.outboundStatusCode = outboundStatusCode; }
    public String getOutboundBody() { return outboundBody; }
    public void setOutboundBody(String outboundBody) { this.outboundBody = outboundBody; }
    public String getInboundBody() { return inboundBody; }
    public void setInboundBody(String inboundBody) { this.inboundBody = inboundBody; }
}
