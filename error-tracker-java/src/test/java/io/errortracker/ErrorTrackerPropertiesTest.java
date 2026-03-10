package io.errortracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ErrorTrackerPropertiesTest.Config.class)
@TestPropertySource(properties = {
    "error-tracker.api-key=test-key-123",
    "error-tracker.endpoint=http://localhost:8080/api/errors"
})
class ErrorTrackerPropertiesTest {

    @EnableConfigurationProperties(ErrorTrackerProperties.class)
    static class Config {}

    @Autowired
    ErrorTrackerProperties properties;

    @Test
    void loadsApiKey() {
        assertThat(properties.getApiKey()).isEqualTo("test-key-123");
    }

    @Test
    void loadsEndpoint() {
        assertThat(properties.getEndpoint()).isEqualTo("http://localhost:8080/api/errors");
    }
}
