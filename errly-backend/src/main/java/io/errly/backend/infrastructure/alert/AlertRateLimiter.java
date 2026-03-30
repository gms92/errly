package io.errly.backend.infrastructure.alert;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class AlertRateLimiter {

    private static final int MAX_PER_HOUR = 10;

    private record Bucket(int count, Instant windowStart) {}

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryAcquire(String projectId) {
        boolean[] acquired = {false};
        buckets.compute(projectId, (key, bucket) -> {
            Instant now = Instant.now();
            if (bucket == null || now.isAfter(bucket.windowStart().plusSeconds(3600))) {
                acquired[0] = true;
                return new Bucket(1, now);
            }
            if (bucket.count() >= MAX_PER_HOUR) {
                return bucket;
            }
            acquired[0] = true;
            return new Bucket(bucket.count() + 1, bucket.windowStart());
        });
        return acquired[0];
    }
}
