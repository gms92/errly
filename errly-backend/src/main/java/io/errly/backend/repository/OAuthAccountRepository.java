package io.errly.backend.repository;

import io.errly.backend.domain.OAuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface OAuthAccountRepository extends JpaRepository<OAuthAccount, String> {
    Optional<OAuthAccount> findByProviderAndProviderId(String provider, String providerId);

    void deleteByUserId(String userId);
}
