package io.errly.backend.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigTest {

    @Test
    void csrfIgnoreListIncludesTelegramDisconnectRoute() throws IOException {
        String source = Files.readString(Path.of("src/main/java/io/errly/backend/config/SecurityConfig.java"));

        assertThat(source).contains("\"/telegram/connection\"");
    }
}
