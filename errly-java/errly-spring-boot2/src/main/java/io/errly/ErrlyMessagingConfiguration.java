package io.errly;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class ErrlyMessagingConfiguration {

    @Configuration
    @ConditionalOnClass(name = "org.springframework.kafka.listener.CommonErrorHandler")
    static class KafkaConfiguration {

        @Bean
        @ConditionalOnMissingBean(CommonErrorHandler.class)
        public CommonErrorHandler errlyKafkaErrorHandler() {
            return new DefaultErrorHandler(
                (record, ex) -> Thread.getDefaultUncaughtExceptionHandler()
                    .uncaughtException(Thread.currentThread(), ex),
                new FixedBackOff(0L, 0L)
            );
        }
    }
}
