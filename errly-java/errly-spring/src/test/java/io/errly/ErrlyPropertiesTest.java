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
    "errly.endpoint=http://localhost:8080/api/errors",
    "errly.tracked-method-endpoint=http://localhost:8080/api/tracked-methods",
    "errly.tracked-methods-enabled=false",
    "errly.source-code-packages[0]=com.myapp",
    "errly.source-code-packages[1]=br.com.company"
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

    @Test
    void loadsTrackedMethodEndpoint() {
        assertThat(properties.getTrackedMethodEndpoint())
                .isEqualTo("http://localhost:8080/api/tracked-methods");
    }

    @Test
    void loadsTrackedMethodsEnabled() {
        assertThat(properties.isTrackedMethodsEnabled()).isFalse();
    }

    @Test
    void loadsSourceCodePackages() {
        assertThat(properties.getSourceCodePackages()).containsExactly("com.myapp", "br.com.company");
    }

    @Test
    void trackedMethodDefaultsRemainEnabled() {
        ErrlyProperties defaultProperties = new ErrlyProperties();

        assertThat(defaultProperties.getTrackedMethodEndpoint())
                .isEqualTo("https://api.errly.io/api/tracked-methods");
        assertThat(defaultProperties.isTrackedMethodsEnabled()).isTrue();
        assertThat(defaultProperties.getSourceCodePackages()).isEmpty();
    }
}
