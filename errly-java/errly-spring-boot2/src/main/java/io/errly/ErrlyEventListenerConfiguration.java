package io.errly;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.SimpleApplicationEventMulticaster;

@Configuration
public class ErrlyEventListenerConfiguration {

    @Bean(name = "applicationEventMulticaster")
    @ConditionalOnMissingBean(name = "applicationEventMulticaster")
    public SimpleApplicationEventMulticaster errlyApplicationEventMulticaster() {
        SimpleApplicationEventMulticaster multicaster = new SimpleApplicationEventMulticaster();
        multicaster.setErrorHandler(ex -> {
            Thread.UncaughtExceptionHandler handler = Thread.getDefaultUncaughtExceptionHandler();
            if (handler != null) {
                handler.uncaughtException(Thread.currentThread(), ex);
            }
        });
        return multicaster;
    }
}
