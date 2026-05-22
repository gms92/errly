package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.User;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.repository.UserRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Repository
public class JpaUserRepository implements UserRepositoryPort {

    private final UserRepository springRepo;

    public JpaUserRepository(UserRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<User> findById(String id) {
        return springRepo.findById(id);
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return springRepo.findByEmail(email);
    }

    @Override
    public Optional<User> findByPasswordResetToken(String passwordResetToken) {
        return springRepo.findByPasswordResetToken(passwordResetToken);
    }

    @Override
    public User save(User user) {
        return springRepo.save(user);
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }
}
