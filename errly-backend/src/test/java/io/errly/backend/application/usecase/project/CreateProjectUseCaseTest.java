package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class CreateProjectUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    PasswordEncoderPort encoder;
    CreateProjectUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        encoder = mock(PasswordEncoderPort.class);
        when(encoder.encode(any())).thenReturn("hashed-key");
        useCase = new CreateProjectUseCase(projectRepo, apiKeyRepo, encoder);
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void createsProjectAndReturnsPlainApiKey() {
        User user = new User();
        user.setEmail("a@b.com");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        assertThat(output.plainApiKey()).hasSize(36); // UUID
    }

    @Test
    void savesProjectWithCorrectUserAndName() {
        User user = new User();
        user.setEmail("a@b.com");

        useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(projectRepo).save(argThat(p ->
                p.getUser() == user && p.getName().equals("My Project")
        ));
    }

    @Test
    void storesHashedApiKey() {
        User user = new User();
        user.setEmail("a@b.com");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(apiKeyRepo).save(argThat(k ->
                k.getKeyPrefix().equals(output.plainApiKey().substring(0, 8)) &&
                k.getKeyHash().equals("hashed-key")
        ));
    }
}
