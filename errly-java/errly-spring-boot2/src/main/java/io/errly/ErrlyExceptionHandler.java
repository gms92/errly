package io.errly;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletRequestWrapper;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.util.ContentCachingRequestWrapper;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ErrlyExceptionHandler {

    private final ErrorSender sender;
    private final BodyMasker bodyMasker;
    private final ErrlyProperties properties;

    public ErrlyExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrlyProperties properties) {
        this.sender = sender;
        this.bodyMasker = bodyMasker;
        this.properties = properties;
    }

    @ExceptionHandler(Exception.class)
    public void handle(Exception ex, HttpServletRequest request) {
        if (!properties.isEnabled()) {
            if (ex instanceof RuntimeException) throw (RuntimeException) ex;
            throw new RuntimeException(ex);
        }
        ErrorPayload payload = ErrorPayload.from(ex, properties.getSourceCodePackages());
        if (request != null) {
            RequestContext ctx = new RequestContext(
                request.getRequestURI(),
                request.getMethod(),
                500
            );
            if (ex instanceof OutboundHttpException) {
                OutboundHttpException outbound = (OutboundHttpException) ex;
                ctx.setOutboundUrl(outbound.getUrl());
                ctx.setOutboundMethod(outbound.getHttpMethod());
                ctx.setOutboundStatusCode(outbound.getStatusCode());
                ctx.setOutboundBody(outbound.getOutboundBody());
            }
            if (properties.isCaptureInboundHttpBody()) {
                ContentCachingRequestWrapper wrapper = unwrapCachingWrapper(request);
                if (wrapper != null) {
                    ctx.setInboundBody(bodyMasker.mask(wrapper.getContentAsByteArray(), request.getContentType()));
                }
            }
            payload.setRequest(ctx);
        }
        ErrorCaptureDeduplicator.markCaptured(ex);
        sender.sendAsync(payload);
        if (ex instanceof RuntimeException) throw (RuntimeException) ex;
        throw new RuntimeException(ex);
    }

    private static ContentCachingRequestWrapper unwrapCachingWrapper(HttpServletRequest request) {
        HttpServletRequest current = request;
        while (current != null) {
            if (current instanceof ContentCachingRequestWrapper) {
                ContentCachingRequestWrapper wrapper = (ContentCachingRequestWrapper) current;
                return wrapper;
            }
            if (current instanceof HttpServletRequestWrapper) {
                HttpServletRequestWrapper wrapper = (HttpServletRequestWrapper) current;
                current = (HttpServletRequest) wrapper.getRequest();
            } else {
                break;
            }
        }
        return null;
    }
}
