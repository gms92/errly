package io.errly.testfixture.boot2;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
class Boot2AsyncService {

    @Async
    public void fail(String marker) {
        throw new IllegalStateException(marker);
    }
}
