package io.errly.backend.service;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
public class AuthService {

    private final UserRepository userRepo;
    private final BCryptPasswordEncoder encoder;
    private final SubscriptionRepository subscriptionRepo;

    public AuthService(UserRepository userRepo,
                       BCryptPasswordEncoder encoder,
                       SubscriptionRepository subscriptionRepo) {
        this.userRepo = userRepo;
        this.encoder = encoder;
        this.subscriptionRepo = subscriptionRepo;
    }

    public User register(String email, String password) {
        if (userRepo.findByEmail(email).isPresent()) {
            throw new IllegalArgumentException("Email already registered");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(encoder.encode(password));
        User saved = userRepo.save(user);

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
        subscriptionRepo.save(sub);

        return saved;
    }

    public User authenticate(String email, String password) {
        User user = userRepo.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("Invalid credentials"));
        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid credentials");
        }
        return user;
    }
}
