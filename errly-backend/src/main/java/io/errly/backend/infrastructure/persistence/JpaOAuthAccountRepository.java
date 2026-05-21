package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.OAuthAccount;
import io.errly.backend.domain.port.OAuthAccountRepositoryPort;
import io.errly.backend.repository.OAuthAccountRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public class JpaOAuthAccountRepository implements OAuthAccountRepositoryPort {

    private final OAuthAccountRepository springRepo;

    public JpaOAuthAccountRepository(OAuthAccountRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<OAuthAccount> findByProviderAndProviderId(String provider, String providerId) {
        return springRepo.findByProviderAndProviderId(provider, providerId);
    }

    @Override
    public OAuthAccount save(OAuthAccount account) {
        return springRepo.save(account);
    }

    @Override
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}
