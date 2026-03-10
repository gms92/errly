package io.errortracker;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;

public class ErrorPayload {

    private String exceptionClass;
    private String message;
    private String stacktrace;
    private String topClass;
    private String topMethod;
    private int topLine;
    private Instant timestamp;
    private JvmContext jvm;
    private RequestContext request;

    public static ErrorPayload from(Throwable ex) {
        ErrorPayload payload = new ErrorPayload();
        payload.exceptionClass = ex.getClass().getName();
        payload.message = ex.getMessage();
        payload.stacktrace = toStacktraceString(ex);
        payload.timestamp = Instant.now();
        payload.jvm = JvmContext.capture();

        StackTraceElement[] elements = ex.getStackTrace();
        if (elements.length > 0) {
            payload.topClass = elements[0].getClassName();
            payload.topMethod = elements[0].getMethodName();
            payload.topLine = elements[0].getLineNumber();
        }

        return payload;
    }

    private static String toStacktraceString(Throwable ex) {
        StringWriter sw = new StringWriter();
        ex.printStackTrace(new PrintWriter(sw));
        return sw.toString();
    }

    public String getExceptionClass() { return exceptionClass; }
    public String getMessage() { return message; }
    public String getStacktrace() { return stacktrace; }
    public String getTopClass() { return topClass; }
    public String getTopMethod() { return topMethod; }
    public int getTopLine() { return topLine; }
    public Instant getTimestamp() { return timestamp; }
    public JvmContext getJvm() { return jvm; }
    public RequestContext getRequest() { return request; }
    public void setRequest(RequestContext request) { this.request = request; }
}
