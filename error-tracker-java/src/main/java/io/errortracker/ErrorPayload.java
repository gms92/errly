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
        payload.timestamp = Instant.now();
        payload.jvm = JvmContext.capture();
        payload.stacktrace = toStacktraceString(ex);

        if (ex instanceof OutboundHttpException outbound) {
            Throwable cause = outbound.getCause();
            payload.exceptionClass = (cause != null) ? cause.getClass().getName() : outbound.getClass().getName();
            payload.message = outbound.getMessage(); // enriched message containing URL

            StackTraceElement[] causeStack = (cause != null) ? cause.getStackTrace() : null;
            StackTraceElement[] stackToUse = (causeStack != null && causeStack.length > 0)
                ? causeStack
                : outbound.getStackTrace();

            if (stackToUse != null && stackToUse.length > 0) {
                payload.topClass = stackToUse[0].getClassName();
                payload.topMethod = stackToUse[0].getMethodName();
                payload.topLine = stackToUse[0].getLineNumber();
            }
        } else {
            payload.exceptionClass = ex.getClass().getName();
            payload.message = ex.getMessage();

            StackTraceElement[] elements = ex.getStackTrace();
            if (elements.length > 0) {
                payload.topClass = elements[0].getClassName();
                payload.topMethod = elements[0].getMethodName();
                payload.topLine = elements[0].getLineNumber();
            }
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
