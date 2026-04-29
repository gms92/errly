package io.errly;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

import java.time.Instant;

@Aspect
public class ErrlyTrackAspect {

    private final TrackedMethodSender sender;
    private final ErrlyProperties props;

    public ErrlyTrackAspect(TrackedMethodSender sender, ErrlyProperties props) {
        this.sender = sender;
        this.props = props;
    }

    @Around(value = "@annotation(track)", argNames = "joinPoint,track")
    public Object around(ProceedingJoinPoint joinPoint, ErrlyTrack track) throws Throwable {
        if (!props.isEnabled() || !props.isTrackedMethodsEnabled()) {
            return joinPoint.proceed();
        }

        long startNanos = System.nanoTime();
        Instant startedAt = Instant.now();
        String className = joinPoint.getSignature().getDeclaringTypeName();
        String methodName = joinPoint.getSignature().getName();
        String group = track.group();

        try {
            Object result = joinPoint.proceed();
            sender.sendAsync(buildPayload(group, className, methodName, startNanos, startedAt, "success"));
            return result;
        } catch (Throwable throwable) {
            sender.sendAsync(buildPayload(group, className, methodName, startNanos, startedAt, "error"));
            throw throwable;
        }
    }

    private TrackedMethodPayload buildPayload(
            String group,
            String className,
            String methodName,
            long startNanos,
            Instant startedAt,
            String status) {
        long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
        return new TrackedMethodPayload(group, className, methodName, durationMs, status, startedAt);
    }
}
