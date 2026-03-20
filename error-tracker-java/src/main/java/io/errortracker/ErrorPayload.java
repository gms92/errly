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
            payload.message = outbound.getMessage();

            StackTraceElement top = firstAppFrame(outbound.getStackTrace());
            if (top != null) {
                payload.topClass = top.getClassName();
                payload.topMethod = top.getMethodName();
                payload.topLine = top.getLineNumber();
            }
        } else {
            payload.exceptionClass = ex.getClass().getName();
            payload.message = ex.getMessage();

            StackTraceElement top = firstAppFrame(ex.getStackTrace());
            if (top != null) {
                payload.topClass = top.getClassName();
                payload.topMethod = top.getMethodName();
                payload.topLine = top.getLineNumber();
            }
        }

        return payload;
    }

    private static final java.util.Set<String> LIB_CLASSES = java.util.Set.of(
        "io.errortracker.ErrorPayload",
        "io.errortracker.ErrorTrackerExceptionHandler",
        "io.errortracker.ErrorTrackerResponseErrorHandler",
        "io.errortracker.ErrorTrackerRestTemplateInterceptor",
        "io.errortracker.OutboundHttpException",
        "io.errortracker.OutboundBodyHolder",
        "io.errortracker.ErrorSender",
        "io.errortracker.BodyMasker",
        "io.errortracker.JvmContext",
        "io.errortracker.RequestContext",
        "io.errortracker.ErrorTrackerAutoConfiguration",
        "io.errortracker.ErrorTrackerProperties",
        "io.errortracker.ErrorTrackerContentCachingFilter",
        "io.errortracker.ErrorTrackerFeignErrorDecoder",
        "io.errortracker.ErrorTrackerWebClientFilter",
        "io.errortracker.EnableErrorTracker"
    );

    private static final String[] SKIP_PREFIXES = {
        "java.", "javax.", "jakarta.", "sun.", "com.sun.",
        "org.springframework.", "org.apache.", "org.tomcat.",
        "org.hibernate.", "net.sf.", "jdk.",
        "com.netflix.", "feign."
    };

    private static StackTraceElement firstAppFrame(StackTraceElement[] elements) {
        if (elements == null) return null;
        for (StackTraceElement e : elements) {
            String cls = e.getClassName();
            if (LIB_CLASSES.contains(cls)) continue;
            boolean skip = false;
            for (String prefix : SKIP_PREFIXES) {
                if (cls.startsWith(prefix)) { skip = true; break; }
            }
            if (!skip) return e;
        }
        return elements.length > 0 ? elements[0] : null;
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
