package io.errortracker;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ErrorTrackerExceptionHandler {

    private final ErrorSender sender;

    public ErrorTrackerExceptionHandler(ErrorSender sender) {
        this.sender = sender;
    }

    @ExceptionHandler(Exception.class)
    public void handle(Exception ex, HttpServletRequest request) {
        ErrorPayload payload = ErrorPayload.from(ex);
        if (request != null) {
            payload.setRequest(new RequestContext(
                request.getRequestURI(),
                request.getMethod(),
                500
            ));
        }
        sender.sendAsync(payload);
        if (ex instanceof RuntimeException re) throw re;
        throw new RuntimeException(ex);
    }
}
