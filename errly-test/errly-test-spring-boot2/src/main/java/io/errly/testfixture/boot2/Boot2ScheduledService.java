package io.errly.testfixture.boot2;

import java.util.concurrent.atomic.AtomicReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
class Boot2ScheduledService {

    private final AtomicReference<String> armedMarker = new AtomicReference<>();

    void arm(String marker) {
        armedMarker.set(marker);
    }

    @Scheduled(fixedDelay = 200)
    void run() {
        String marker = armedMarker.getAndSet(null);
        if (marker != null) {
            throw new IllegalStateException(marker);
        }
    }
}
