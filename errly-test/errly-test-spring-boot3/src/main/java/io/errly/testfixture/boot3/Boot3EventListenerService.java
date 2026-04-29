package io.errly.testfixture.boot3;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Service
class Boot3EventListenerService {

    @EventListener
    public void onEvent(Boot3CoverageEvent event) {
        throw new IllegalStateException(event.marker());
    }
}
