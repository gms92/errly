package io.errly.backend.infrastructure.telegram;

import io.errly.backend.config.ErrlyBackendConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class TelegramPropertiesBindingTest {

    @Test
    void registersTelegramPropertiesForConfigurationBinding() {
        EnableConfigurationProperties annotation = ErrlyBackendConfig.class.getAnnotation(EnableConfigurationProperties.class);

        assertThat(annotation).isNotNull();
        assertThat(Arrays.asList(annotation.value())).contains(TelegramProperties.class);
    }

    @Test
    void doesNotRegisterTelegramPropertiesAsComponent() {
        assertThat(TelegramProperties.class.isAnnotationPresent(Component.class)).isFalse();
    }
}
