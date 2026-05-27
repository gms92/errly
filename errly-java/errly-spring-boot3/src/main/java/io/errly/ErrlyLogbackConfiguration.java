package io.errly;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnClass(name = "ch.qos.logback.classic.LoggerContext")
public class ErrlyLogbackConfiguration {

    @Bean
    public ErrlyLogbackAppender errlyLogbackAppender(ErrorSender errorSender, ErrlyProperties props) {
        LoggerContext ctx = (LoggerContext) LoggerFactory.getILoggerFactory();
        ErrlyLogbackAppender appender = new ErrlyLogbackAppender(errorSender, props);
        appender.setContext(ctx);
        appender.start();
        ctx.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(appender);
        return appender;
    }
}
