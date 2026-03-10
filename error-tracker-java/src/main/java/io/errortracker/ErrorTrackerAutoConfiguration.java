package io.errortracker;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@AutoConfiguration
@EnableConfigurationProperties(ErrorTrackerProperties.class)
public class ErrorTrackerAutoConfiguration {
}
