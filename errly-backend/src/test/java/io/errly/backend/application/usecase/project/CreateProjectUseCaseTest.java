package io.errly.backend.application.usecase.project;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class CreateProjectUseCaseTest {

    ProjectRepositoryPort projectRepo;
    ApiKeyRepositoryPort apiKeyRepo;
    PasswordEncoderPort encoder;
    SubscriptionRepositoryPort subscriptionRepo;
    CreateProjectUseCase useCase;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepositoryPort.class);
        apiKeyRepo = mock(ApiKeyRepositoryPort.class);
        encoder = mock(PasswordEncoderPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        when(encoder.encode(any())).thenReturn("hashed-key");
        useCase = new CreateProjectUseCase(projectRepo, apiKeyRepo, encoder, subscriptionRepo);
        when(projectRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(apiKeyRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of());
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(subscription(Plan.FREE)));
    }

    @Test
    void createsProjectAndReturnsPlainApiKey() {
        User user = user("user-1", "a@b.com");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        assertThat(output.plainApiKey()).hasSize(36); // UUID
    }

    @Test
    void savesProjectWithCorrectUserAndName() {
        User user = user("user-1", "a@b.com");

        useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(projectRepo).save(argThat(p ->
                p.getUser() == user && p.getName().equals("My Project")
        ));
    }

    @Test
    void storesHashedApiKey() {
        User user = user("user-1", "a@b.com");

        var output = useCase.execute(new CreateProjectUseCase.Input(user, "My Project"));

        verify(apiKeyRepo).save(argThat(k ->
                k.getKeyPrefix().equals(output.plainApiKey().substring(0, 8)) &&
                k.getKeyHash().equals("hashed-key")
        ));
    }

    @Test
    void rejectsProjectCreationWhenPlanLimitIsReached() {
        User user = user("user-1", "a@b.com");
        when(projectRepo.findByUserId("user-1")).thenReturn(List.of(new io.errly.backend.domain.Project()));

        assertThatThrownBy(() -> useCase.execute(new CreateProjectUseCase.Input(user, "My Project")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Project limit reached");

        verify(projectRepo, never()).save(any());
        verify(apiKeyRepo, never()).save(any());
    }

    private User user(String id, String email) {
        User user = new User();
        user.setEmail(email);
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private Subscription subscription(Plan plan) {
        Subscription subscription = new Subscription();
        subscription.setUserId("user-1");
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(LocalDate.now());
        subscription.setCurrentPeriodEnd(LocalDate.now().plusMonths(1));
        return subscription;
    }
}
