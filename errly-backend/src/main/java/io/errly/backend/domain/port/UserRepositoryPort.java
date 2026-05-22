package io.errly.backend.domain.port;

import io.errly.backend.domain.User;
import java.util.Optional;

public interface UserRepositoryPort {
    Optional<User> findById(String id);
    Optional<User> findByEmail(String email);
    Optional<User> findByPasswordResetToken(String passwordResetToken);
    User save(User user);
    void deleteById(String id);
}
