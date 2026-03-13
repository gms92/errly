package io.errortracker;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.ContentCachingRequestWrapper;

@RestControllerAdvice
public class ErrorTrackerExceptionHandler {

    private final ErrorSender sender;
    private final BodyMasker bodyMasker;
    private final ErrorTrackerProperties properties;

    public ErrorTrackerExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties properties) {
        this.sender = sender;
        this.bodyMasker = bodyMasker;
        this.properties = properties;
    }

    @ExceptionHandler(Exception.class)
    public void handle(Exception ex, HttpServletRequest request) {
        ErrorPayload payload = ErrorPayload.from(ex);
        if (request != null) {
            RequestContext ctx = new RequestContext(
                request.getRequestURI(),
                request.getMethod(),
                500
            );
            if (ex instanceof OutboundHttpException outbound) {
                ctx.setOutboundUrl(outbound.getUrl());
                ctx.setOutboundMethod(outbound.getHttpMethod());
                ctx.setOutboundStatusCode(outbound.getStatusCode());
                ctx.setOutboundBody(outbound.getOutboundBody());
            }
            if (properties.isCaptureInboundHttpBody()
                    && request instanceof ContentCachingRequestWrapper wrapper) {
                ctx.setInboundBody(bodyMasker.mask(wrapper.getContentAsByteArray(), request.getContentType()));
            }
            payload.setRequest(ctx);
        }
        sender.sendAsync(payload);
        if (ex instanceof RuntimeException re) throw re;
        throw new RuntimeException(ex);
    }
}
