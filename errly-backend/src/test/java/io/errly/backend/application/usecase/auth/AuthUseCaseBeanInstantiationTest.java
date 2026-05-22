package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.port.EmailNotificationPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class AuthUseCaseBeanInstantiationTest {

    @Test
    void springCanInstantiatePasswordResetUseCases() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("test", Map.of("app.base-url", "http://localhost:8080")));
            context.registerBean(UserRepositoryPort.class, () -> mock(UserRepositoryPort.class));
            context.registerBean(EmailNotificationPort.class, () -> mock(EmailNotificationPort.class));
            context.registerBean(PasswordEncoderPort.class, () -> mock(PasswordEncoderPort.class));
            context.register(PasswordResetTokenGenerator.class, RequestPasswordResetUseCase.class, ResetPasswordUseCase.class);

            context.refresh();

            assertThat(context.getBean(RequestPasswordResetUseCase.class)).isNotNull();
            assertThat(context.getBean(ResetPasswordUseCase.class)).isNotNull();
        }
    }
}
