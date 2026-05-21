package io.errly.backend.domain.port;

import io.errly.backend.domain.OAuthAccount;
import java.util.Optional;

public interface OAuthAccountRepositoryPort {
    Optional<OAuthAccount> findByProviderAndProviderId(String provider, String providerId);
    OAuthAccount save(OAuthAccount account);
    void deleteByUserId(String userId);
}
