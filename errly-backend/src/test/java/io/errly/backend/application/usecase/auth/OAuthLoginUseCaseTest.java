package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.OAuthAccount;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.OAuthAccountRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class OAuthLoginUseCaseTest {

    UserRepositoryPort userRepo;
    OAuthAccountRepositoryPort oAuthAccountRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    OAuthLoginUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        oAuthAccountRepo = mock(OAuthAccountRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        useCase = new OAuthLoginUseCase(userRepo, oAuthAccountRepo, subscriptionRepo);
        when(userRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(subscriptionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(oAuthAccountRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    void criaNovoUsuarioQuandoEmailNaoExiste() {
        when(oAuthAccountRepo.findByProviderAndProviderId("GOOGLE", "google-sub-123"))
                .thenReturn(Optional.empty());
        when(userRepo.findByEmail("novo@example.com")).thenReturn(Optional.empty());

        User result = useCase.execute(new OAuthLoginUseCase.Input("novo@example.com", "GOOGLE", "google-sub-123"));

        assertThat(result.getEmail()).isEqualTo("novo@example.com");
        verify(userRepo).save(argThat(u -> "novo@example.com".equals(u.getEmail())));
        verify(subscriptionRepo).save(any(Subscription.class));
        verify(oAuthAccountRepo).save(argThat(a ->
                "GOOGLE".equals(a.getProvider()) && "google-sub-123".equals(a.getProviderId())
        ));
    }

    @Test
    void vinculaContaExistentePorEmailSemCriarNovoUsuario() {
        when(oAuthAccountRepo.findByProviderAndProviderId("GITHUB", "gh-456"))
                .thenReturn(Optional.empty());
        User existingUser = userWithId("user-abc");
        when(userRepo.findByEmail("existente@example.com")).thenReturn(Optional.of(existingUser));

        User result = useCase.execute(new OAuthLoginUseCase.Input("existente@example.com", "GITHUB", "gh-456"));

        assertThat(result).isSameAs(existingUser);
        verify(userRepo, never()).save(any());
        verify(subscriptionRepo, never()).save(any());
        verify(oAuthAccountRepo).save(argThat(a ->
                "GITHUB".equals(a.getProvider()) &&
                "gh-456".equals(a.getProviderId()) &&
                "user-abc".equals(a.getUserId())
        ));
    }

    @Test
    void retornaUsuarioExistenteQuandoOAuthAccountJaEstaCadastrada() throws Exception {
        User existingUser = userWithId("user-xyz");
        OAuthAccount existingAccount = new OAuthAccount();
        existingAccount.setUserId("user-xyz");
        existingAccount.setProvider("GOOGLE");
        existingAccount.setProviderId("google-sub-999");

        when(oAuthAccountRepo.findByProviderAndProviderId("GOOGLE", "google-sub-999"))
                .thenReturn(Optional.of(existingAccount));
        when(userRepo.findById("user-xyz")).thenReturn(Optional.of(existingUser));

        User result = useCase.execute(
                new OAuthLoginUseCase.Input("qualquer@example.com", "GOOGLE", "google-sub-999")
        );

        assertThat(result).isSameAs(existingUser);
        verify(userRepo, never()).save(any());
        verify(oAuthAccountRepo, never()).save(any());
        verify(subscriptionRepo, never()).save(any());
    }

    // Helper: cria um User com id setado via reflection (JPA seta o id em produção)
    private User userWithId(String id) {
        User user = new User();
        try {
            Field field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return user;
    }
}
