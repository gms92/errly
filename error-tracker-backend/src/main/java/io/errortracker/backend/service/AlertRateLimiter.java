package io.errortracker.backend.service;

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
        Instant now = Instant.now();
        Bucket bucket = buckets.get(projectId);

        if (bucket == null || now.isAfter(bucket.windowStart().plusSeconds(3600))) {
            buckets.put(projectId, new Bucket(1, now));
            return true;
        }

        if (bucket.count() >= MAX_PER_HOUR) {
            return false;
        }

        buckets.put(projectId, new Bucket(bucket.count() + 1, bucket.windowStart()));
        return true;
    }
}
