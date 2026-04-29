package io.errly.testfixture.boot2;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Service
class Boot2EventListenerService {

    @EventListener
    public void onEvent(Boot2CoverageEvent event) {
        throw new IllegalStateException(event.marker());
    }
}
