package io.errly;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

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
        return from(ex, Collections.emptyList());
    }

    public static ErrorPayload from(Throwable ex, List<String> sourceCodePackages) {
        ErrorPayload payload = new ErrorPayload();
        payload.timestamp = Instant.now();
        payload.jvm = JvmContext.capture();
        payload.stacktrace = toStacktraceString(ex);
        List<String> normalizedSourcePackages = normalizeSourcePackages(sourceCodePackages);

        if (ex instanceof OutboundHttpException) {
            OutboundHttpException outbound = (OutboundHttpException) ex;
            Throwable cause = outbound.getCause();
            payload.exceptionClass = (cause != null) ? cause.getClass().getName() : outbound.getClass().getName();
            payload.message = outbound.getMessage();

            StackTraceElement top = selectTopFrame(
                cause != null ? cause.getStackTrace() : null,
                outbound.getStackTrace(),
                normalizedSourcePackages
            );
            if (top != null) {
                payload.topClass = top.getClassName();
                payload.topMethod = top.getMethodName();
                payload.topLine = top.getLineNumber();
            }
        } else {
            payload.exceptionClass = ex.getClass().getName();
            payload.message = ex.getMessage();

            StackTraceElement top = selectTopFrame(ex.getStackTrace(), null, normalizedSourcePackages);
            if (top != null) {
                payload.topClass = top.getClassName();
                payload.topMethod = top.getMethodName();
                payload.topLine = top.getLineNumber();
            }
        }

        return payload;
    }

    private static final java.util.Set<String> LIB_CLASSES = java.util.Set.of(
        "io.errly.ErrorPayload",
        "io.errly.ErrlyExceptionHandler",
        "io.errly.ErrlyUncaughtExceptionHandler",
        "io.errly.ErrlyResponseErrorHandler",
        "io.errly.ErrlyRestTemplateInterceptor",
        "io.errly.OutboundHttpException",
        "io.errly.OutboundBodyHolder",
        "io.errly.ErrorSender",
        "io.errly.BodyMasker",
        "io.errly.JvmContext",
        "io.errly.RequestContext",
        "io.errly.ErrlyAutoConfiguration",
        "io.errly.ErrlyProperties",
        "io.errly.ErrlyContentCachingFilter",
        "io.errly.ErrlyFeignErrorDecoder",
        "io.errly.ErrlyWebClientFilter",
        "io.errly.EnableErrly"
    );

    private static final String[] SKIP_PREFIXES = {
        "java.", "javax.", "jakarta.", "sun.", "com.sun.",
        "org.springframework.", "org.apache.", "org.tomcat.",
        "org.hibernate.", "net.sf.", "jdk.",
        "com.netflix.", "com.fasterxml.", "com.google.gson.",
        "okhttp3.", "okio.", "reactor.", "io.netty.",
        "kotlin.", "kotlinx.", "org.slf4j.", "ch.qos.logback.",
        "feign."
    };

    private static StackTraceElement selectTopFrame(
        StackTraceElement[] primary,
        StackTraceElement[] secondary,
        List<String> sourceCodePackages
    ) {
        StackTraceElement top = firstSourceFrame(primary, sourceCodePackages);
        if (top != null) return top;

        top = firstSourceFrame(secondary, sourceCodePackages);
        if (top != null) return top;

        top = firstNonLibraryFrame(primary);
        if (top != null) return top;

        top = firstNonLibraryFrame(secondary);
        if (top != null) return top;

        if (primary != null && primary.length > 0) return primary[0];
        if (secondary != null && secondary.length > 0) return secondary[0];
        return null;
    }

    private static StackTraceElement firstSourceFrame(StackTraceElement[] elements, List<String> sourceCodePackages) {
        if (elements == null || sourceCodePackages.isEmpty()) return null;
        for (StackTraceElement e : elements) {
            if (matchesSourcePackage(e.getClassName(), sourceCodePackages)) {
                return e;
            }
        }
        return null;
    }

    private static StackTraceElement firstNonLibraryFrame(StackTraceElement[] elements) {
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
        return null;
    }

    private static boolean matchesSourcePackage(String className, List<String> sourceCodePackages) {
        for (String sourcePackage : sourceCodePackages) {
            if (className.equals(sourcePackage) || className.startsWith(sourcePackage + ".")) {
                return true;
            }
        }
        return false;
    }

    private static List<String> normalizeSourcePackages(List<String> sourceCodePackages) {
        if (sourceCodePackages == null || sourceCodePackages.isEmpty()) {
            return Collections.emptyList();
        }
        return sourceCodePackages.stream()
            .filter(v -> v != null && !v.isBlank())
            .map(String::trim)
            .collect(Collectors.toList());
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
