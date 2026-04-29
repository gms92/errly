package io.errly.testfixture.boot3;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
class Boot3AsyncService {

    @Async
    public void fail(String marker) {
        throw new IllegalStateException(marker);
    }
}
