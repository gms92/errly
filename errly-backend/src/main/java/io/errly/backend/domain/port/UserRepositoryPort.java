package io.errly.backend.domain.port;

import io.errly.backend.domain.User;
import java.util.Optional;

public interface UserRepositoryPort {
    Optional<User> findByEmail(String email);
    User save(User user);
}
