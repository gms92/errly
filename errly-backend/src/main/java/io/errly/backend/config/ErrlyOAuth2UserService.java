package io.errly.backend.config;

import io.errly.backend.application.usecase.auth.OAuthLoginUseCase;
import io.errly.backend.domain.User;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2UserAuthority;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ErrlyOAuth2UserService extends DefaultOAuth2UserService {

    private final OAuthLoginUseCase oAuthLoginUseCase;
    private final RestTemplate restTemplate;

    public ErrlyOAuth2UserService(OAuthLoginUseCase oAuthLoginUseCase, RestTemplate restTemplate) {
        this.oAuthLoginUseCase = oAuthLoginUseCase;
        this.restTemplate = restTemplate;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);

        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        String provider = registrationId.toUpperCase();
        String providerId = oAuth2User.getName();
        String email = extractEmail(registrationId, userRequest.getAccessToken().getTokenValue(), oAuth2User);

        if (email == null) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("email_not_found"),
                    "Email not provided by OAuth provider: " + provider
            );
        }

        User user = oAuthLoginUseCase.execute(
                new OAuthLoginUseCase.Input(email.toLowerCase(), provider, providerId)
        );

        String userId = user.getId();
        if (userId == null) {
            throw new IllegalStateException("User ID is null after save — persistence issue");
        }
        Map<String, Object> attrs = Map.of("email", user.getEmail(), "id", userId);
        return new DefaultOAuth2User(
                Set.of(new OAuth2UserAuthority(attrs)),
                attrs,
                "email"
        );
    }

    private String extractEmail(String registrationId, String accessToken, OAuth2User oAuth2User) {
        String email = oAuth2User.getAttribute("email");
        if (email != null) return email;

        // GitHub users with private emails need a separate API call
        if ("github".equals(registrationId)) {
            return fetchGithubPrimaryEmail(accessToken);
        }

        return null;
    }

    private String fetchGithubPrimaryEmail(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);

        try {
            var response = restTemplate.exchange(
                    "https://api.github.com/user/emails",
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    new ParameterizedTypeReference<List<Map<String, Object>>>() {}
            );

            if (response.getBody() == null) return null;

            return response.getBody().stream()
                    .filter(e -> Boolean.TRUE.equals(e.get("primary")))
                    .map(e -> (String) e.get("email"))
                    .findFirst()
                    .orElse(null);
        } catch (RestClientException ex) {
            throw new OAuth2AuthenticationException(
                    new OAuth2Error("github_email_fetch_failed"),
                    "Failed to fetch GitHub primary email: " + ex.getMessage(), ex
            );
        }
    }
}
