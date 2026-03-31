package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class RegisterUserUseCase {

    private final UserRepositoryPort userRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;
    private final PasswordEncoderPort encoder;

    public RegisterUserUseCase(UserRepositoryPort userRepository,
                               SubscriptionRepositoryPort subscriptionRepository,
                               PasswordEncoderPort encoder) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.encoder = encoder;
    }

    public record Input(String email, String password) {}
    public record Output(String userId, String email) {}

    public Output execute(Input input) {
        if (input.email() == null || !input.email().matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalArgumentException("Invalid email format");
        }
        if (input.password() == null || input.password().length() < 8) {
            throw new IllegalArgumentException("Invalid password: must be at least 8 characters");
        }

        String normalizedEmail = input.email().toLowerCase();

        userRepository.findByEmail(normalizedEmail).ifPresent(u -> {
            throw new IllegalArgumentException("Email already registered");
        });

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setPasswordHash(encoder.encode(input.password()));
        User saved = userRepository.save(user);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int anchorDay = Math.min(today.getDayOfMonth(), 28);

        Subscription sub = new Subscription();
        sub.setUserId(saved.getId());
        sub.setPlan(Plan.FREE);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setBillingAnchorDay(anchorDay);
        sub.setCurrentPeriodStart(today);
        sub.setCurrentPeriodEnd(today.plusMonths(1).withDayOfMonth(anchorDay));
        sub.setErrorCountCurrentPeriod(0L);
        sub.setWarningEmailSent(false);
        sub.setLimitEmailSent(false);
        subscriptionRepository.save(sub);

        return new Output(saved.getId(), saved.getEmail());
    }
}
