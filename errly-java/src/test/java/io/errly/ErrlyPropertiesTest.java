package io.errly;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = ErrlyPropertiesTest.Config.class)
@TestPropertySource(properties = {
    "errly.api-key=test-key-123",
    "errly.endpoint=http://localhost:8080/api/errors"
})
class ErrlyPropertiesTest {

    @EnableConfigurationProperties(ErrlyProperties.class)
    static class Config {}

    @Autowired
    ErrlyProperties properties;

    @Test
    void loadsApiKey() {
        assertThat(properties.getApiKey()).isEqualTo("test-key-123");
    }

    @Test
    void loadsEndpoint() {
        assertThat(properties.getEndpoint()).isEqualTo("http://localhost:8080/api/errors");
    }

    @Test
    void enabledIsTrueByDefault() {
        assertThat(properties.isEnabled()).isTrue();
    }
}
