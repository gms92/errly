package io.errortracker;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@EnableConfigurationProperties(ErrorTrackerProperties.class)
public class ErrorTrackerAutoConfiguration {

    @Bean
    public ErrorSender errorSender(ErrorTrackerProperties props) {
        return new ErrorSender(props.getEndpoint(), props.getApiKey());
    }

    @Bean
    public ErrorTrackerExceptionHandler errorTrackerExceptionHandler(ErrorSender sender) {
        return new ErrorTrackerExceptionHandler(sender);
    }
}
