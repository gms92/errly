# OAuth2 Login — Google e GitHub

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Adicionar login via Google e GitHub com vinculação automática de contas pelo email.

**Architecture:** Spring OAuth2 Client com `ErrlyOAuth2UserService` customizado que chama `OAuthLoginUseCase`. O use case busca/cria usuários e vincula contas OAuth na tabela `oauth_accounts`. O Spring Security gerencia o redirect, a troca de token e a sessão.

**Tech Stack:** Spring Boot 3.2, Spring Security OAuth2 Client, JPA (PostgreSQL), Thymeleaf

---

## File Map

**Criar:**
- `errly-backend/src/main/java/io/errly/backend/domain/OAuthAccount.java`
- `errly-backend/src/main/java/io/errly/backend/domain/port/OAuthAccountRepositoryPort.java`
- `errly-backend/src/main/java/io/errly/backend/repository/OAuthAccountRepository.java`
- `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaOAuthAccountRepository.java`
- `errly-backend/src/main/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCase.java`
- `errly-backend/src/main/java/io/errly/backend/config/ErrlyOAuth2UserService.java`
- `errly-backend/src/test/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCaseTest.java`

**Modificar:**
- `errly-backend/pom.xml` — adicionar `spring-boot-starter-oauth2-client`
- `errly-backend/src/main/java/io/errly/backend/domain/User.java` — tornar `passwordHash` nullable
- `errly-backend/src/main/java/io/errly/backend/config/SecurityConfig.java` — adicionar `.oauth2Login()`
- `errly-backend/src/main/resources/application.yml` — config oauth2
- `errly-backend/src/main/resources/templates/auth/login.html` — botões OAuth
- `errly-backend/src/main/resources/templates/auth/register.html` — botões OAuth

---

### Task 1: Adicionar dependência OAuth2 Client

**Files:**
- Modify: `errly-backend/pom.xml`

- [ ] **Step 1: Adicionar dependência ao pom.xml**

No `pom.xml`, dentro de `<dependencies>`, adicionar após a dependência `spring-boot-starter-security`:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-client</artifactId>
</dependency>
```

- [ ] **Step 2: Compilar para verificar que a dependência é resolvida**

```bash
cd errly-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add errly-backend/pom.xml
git commit -m "adiciona dependencia spring-boot-starter-oauth2-client"
```

---

### Task 2: Criar entidade OAuthAccount

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/OAuthAccount.java`

- [ ] **Step 1: Criar a entidade**

```java
package io.errly.backend.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "oauth_accounts", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"provider", "provider_id"})
})
public class OAuthAccount {

    @Id @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(nullable = false)
    private String provider;

    @Column(name = "provider_id", nullable = false)
    private String providerId;

    public String getId() { return id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
}
```

- [ ] **Step 2: Compilar**

```bash
cd errly-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/OAuthAccount.java
git commit -m "adiciona entidade OAuthAccount"
```

---

### Task 3: Criar repositório OAuthAccount

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/domain/port/OAuthAccountRepositoryPort.java`
- Create: `errly-backend/src/main/java/io/errly/backend/repository/OAuthAccountRepository.java`
- Create: `errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaOAuthAccountRepository.java`

- [ ] **Step 1: Criar a port**

```java
package io.errly.backend.domain.port;

import io.errly.backend.domain.OAuthAccount;
import java.util.Optional;

public interface OAuthAccountRepositoryPort {
    Optional<OAuthAccount> findByProviderAndProviderId(String provider, String providerId);
    OAuthAccount save(OAuthAccount account);
}
```

- [ ] **Step 2: Criar o Spring Data repository**

```java
package io.errly.backend.repository;

import io.errly.backend.domain.OAuthAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface OAuthAccountRepository extends JpaRepository<OAuthAccount, String> {
    Optional<OAuthAccount> findByProviderAndProviderId(String provider, String providerId);
}
```

- [ ] **Step 3: Criar o adapter JPA**

```java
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
}
```

- [ ] **Step 4: Compilar**

```bash
cd errly-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/port/OAuthAccountRepositoryPort.java \
        errly-backend/src/main/java/io/errly/backend/repository/OAuthAccountRepository.java \
        errly-backend/src/main/java/io/errly/backend/infrastructure/persistence/JpaOAuthAccountRepository.java
git commit -m "adiciona repositorio OAuthAccount (port, spring data e adapter jpa)"
```

---

### Task 4: Implementar OAuthLoginUseCase com TDD

**Files:**
- Create: `errly-backend/src/test/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCaseTest.java`
- Create: `errly-backend/src/main/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCase.java`

- [ ] **Step 1: Escrever os testes (vão falhar pois a classe não existe)**

```java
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

        useCase.execute(new OAuthLoginUseCase.Input("novo@example.com", "GOOGLE", "google-sub-123"));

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

        useCase.execute(new OAuthLoginUseCase.Input("existente@example.com", "GITHUB", "gh-456"));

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
```

- [ ] **Step 2: Rodar os testes para confirmar que falham**

```bash
cd errly-backend && mvn test -pl . -Dtest=OAuthLoginUseCaseTest -q 2>&1 | tail -20
```

Expected: COMPILATION ERROR — `OAuthLoginUseCase` não existe ainda.

- [ ] **Step 3: Implementar OAuthLoginUseCase**

```java
package io.errly.backend.application.usecase.auth;

import io.errly.backend.domain.*;
import io.errly.backend.domain.port.*;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Component
public class OAuthLoginUseCase {

    private final UserRepositoryPort userRepository;
    private final OAuthAccountRepositoryPort oAuthAccountRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;

    public OAuthLoginUseCase(UserRepositoryPort userRepository,
                              OAuthAccountRepositoryPort oAuthAccountRepository,
                              SubscriptionRepositoryPort subscriptionRepository) {
        this.userRepository = userRepository;
        this.oAuthAccountRepository = oAuthAccountRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    public record Input(String email, String provider, String providerId) {}

    public User execute(Input input) {
        return oAuthAccountRepository
                .findByProviderAndProviderId(input.provider(), input.providerId())
                .map(account -> userRepository.findById(account.getUserId())
                        .orElseThrow(() -> new IllegalStateException(
                                "User not found for OAuth account: " + account.getUserId())))
                .orElseGet(() -> {
                    User user = userRepository.findByEmail(input.email())
                            .orElseGet(() -> createUser(input.email()));

                    OAuthAccount account = new OAuthAccount();
                    account.setUserId(user.getId());
                    account.setProvider(input.provider());
                    account.setProviderId(input.providerId());
                    oAuthAccountRepository.save(account);

                    return user;
                });
    }

    private User createUser(String email) {
        User user = new User();
        user.setEmail(email);
        // passwordHash fica null para usuários OAuth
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

        return saved;
    }
}
```

- [ ] **Step 4: Rodar os testes e confirmar que passam**

```bash
cd errly-backend && mvn test -Dtest=OAuthLoginUseCaseTest -q 2>&1 | tail -10
```

Expected: BUILD SUCCESS, Tests run: 3, Failures: 0

- [ ] **Step 5: Commit**

```bash
git add errly-backend/src/test/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCaseTest.java \
        errly-backend/src/main/java/io/errly/backend/application/usecase/auth/OAuthLoginUseCase.java
git commit -m "adiciona OAuthLoginUseCase com testes (cria, vincula e retorna usuario oauth)"
```

---

### Task 5: Tornar passwordHash nullable em User

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/domain/User.java`

Usuários criados via OAuth não têm senha. A constraint `nullable = false` precisa ser removida.

- [ ] **Step 1: Remover nullable = false do campo passwordHash**

Em `User.java`, trocar:
```java
@Column(nullable = false)
private String passwordHash;
```
por:
```java
private String passwordHash;
```

- [ ] **Step 2: Rodar todos os testes**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -15
```

Expected: BUILD SUCCESS — nenhum teste quebrado.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/domain/User.java
git commit -m "torna passwordHash nullable para suportar usuarios oauth"
```

---

### Task 6: Criar ErrlyOAuth2UserService

**Files:**
- Create: `errly-backend/src/main/java/io/errly/backend/config/ErrlyOAuth2UserService.java`

Este serviço é o ponto de integração entre o Spring Security OAuth2 e o `OAuthLoginUseCase`. Ele extrai o email e o providerId do provedor, tratando o caso especial do GitHub (emails privados exigem chamada extra à API `/user/emails`).

- [ ] **Step 1: Criar ErrlyOAuth2UserService**

```java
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
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ErrlyOAuth2UserService extends DefaultOAuth2UserService {

    private final OAuthLoginUseCase oAuthLoginUseCase;

    public ErrlyOAuth2UserService(OAuthLoginUseCase oAuthLoginUseCase) {
        this.oAuthLoginUseCase = oAuthLoginUseCase;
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

        Map<String, Object> attrs = Map.of("email", user.getEmail(), "id", user.getId() != null ? user.getId() : "");
        return new DefaultOAuth2User(
                Set.of(new OAuth2UserAuthority(attrs)),
                attrs,
                "email"
        );
    }

    private String extractEmail(String registrationId, String accessToken, OAuth2User oAuth2User) {
        String email = oAuth2User.getAttribute("email");
        if (email != null) return email;

        // GitHub pode ter email privado — busca na API de emails
        if ("github".equals(registrationId)) {
            return fetchGithubPrimaryEmail(accessToken);
        }

        return null;
    }

    private String fetchGithubPrimaryEmail(String accessToken) {
        RestTemplate restTemplate = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);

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
    }
}
```

- [ ] **Step 2: Compilar**

```bash
cd errly-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/config/ErrlyOAuth2UserService.java
git commit -m "adiciona ErrlyOAuth2UserService para integracao oauth2 com spring security"
```

---

### Task 7: Configurar OAuth2 no SecurityConfig

**Files:**
- Modify: `errly-backend/src/main/java/io/errly/backend/config/SecurityConfig.java`

- [ ] **Step 1: Injetar ErrlyOAuth2UserService e adicionar oauth2Login ao filterChain**

Substituir o conteúdo completo de `SecurityConfig.java` por:

```java
package io.errly.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@ConditionalOnWebApplication
public class SecurityConfig {

    private final ErrlyOAuth2UserService oAuth2UserService;

    public SecurityConfig(ErrlyOAuth2UserService oAuth2UserService) {
        this.oAuth2UserService = oAuth2UserService;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/errors", "/projects/*/alerts")
            )
            .headers(headers -> headers
                .contentSecurityPolicy(csp ->
                    csp.policyDirectives("default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'"))
                .frameOptions(frame -> frame.deny())
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/errors").permitAll()
                .requestMatchers("/auth/login", "/auth/register").permitAll()
                .requestMatchers("/oauth2/authorization/**", "/login/oauth2/code/**").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/auth/login")
                .loginProcessingUrl("/auth/login")
                .defaultSuccessUrl("/dashboard", true)
                .failureUrl("/auth/login?error=true")
                .usernameParameter("email")
                .passwordParameter("password")
                .permitAll()
            )
            .oauth2Login(oauth -> oauth
                .loginPage("/auth/login")
                .defaultSuccessUrl("/dashboard", true)
                .userInfoEndpoint(userInfo -> userInfo
                    .userService(oAuth2UserService)
                )
            )
            .logout(logout -> logout
                .logoutUrl("/auth/logout")
                .logoutSuccessUrl("/auth/login")
                .permitAll()
            );
        return http.build();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
```

- [ ] **Step 2: Compilar**

```bash
cd errly-backend && mvn compile -q
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Rodar todos os testes**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -15
```

Expected: BUILD SUCCESS — nenhum teste quebrado.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/java/io/errly/backend/config/SecurityConfig.java
git commit -m "adiciona oauth2Login ao SecurityConfig"
```

---

### Task 8: Adicionar configuração OAuth2 no application.yml

**Files:**
- Modify: `errly-backend/src/main/resources/application.yml`

- [ ] **Step 1: Adicionar bloco oauth2 ao application.yml**

Adicionar ao final do bloco `spring:` (antes de `app:`):

```yaml
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: ${GOOGLE_CLIENT_ID:disabled}
            client-secret: ${GOOGLE_CLIENT_SECRET:disabled}
            scope: email, profile
          github:
            client-id: ${GITHUB_CLIENT_ID:disabled}
            client-secret: ${GITHUB_CLIENT_SECRET:disabled}
            scope: user:email
```

O valor padrão `disabled` evita erros de startup em ambientes sem as variáveis configuradas. Para usar OAuth em dev, definir `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GITHUB_CLIENT_ID` e `GITHUB_CLIENT_SECRET` nas variáveis de ambiente (ou no arquivo `.env`).

O arquivo completo ficará assim:

```yaml
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5433/errly}
    username: ${DB_USERNAME:errly}
    password: ${DB_PASSWORD:errly}
  jpa:
    hibernate:
      ddl-auto: ${JPA_DDL_AUTO:validate}
    show-sql: false
  data:
    mongodb:
      uri: ${MONGO_URI:mongodb://localhost:27017/errly}
      auto-index-creation: true
  mail:
    host: ${MAIL_HOST:smtp.gmail.com}
    port: ${MAIL_PORT:587}
    username: ${MAIL_USERNAME:noreply@example.com}
    password: ${MAIL_PASSWORD:dummy}
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: ${GOOGLE_CLIENT_ID:disabled}
            client-secret: ${GOOGLE_CLIENT_SECRET:disabled}
            scope: email, profile
          github:
            client-id: ${GITHUB_CLIENT_ID:disabled}
            client-secret: ${GITHUB_CLIENT_SECRET:disabled}
            scope: user:email
  servlet:
    session:
      cookie:
        http-only: true
        secure: ${SESSION_COOKIE_SECURE:true}
        same-site: strict

app:
  base-url: ${APP_BASE_URL:http://localhost:8080}

server:
  port: 8080
```

- [ ] **Step 2: Compilar e rodar testes**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -15
```

Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/resources/application.yml
git commit -m "adiciona configuracao oauth2 client no application.yml"
```

---

### Task 9: Adicionar botões OAuth nas páginas de login e registro

**Files:**
- Modify: `errly-backend/src/main/resources/templates/auth/login.html`
- Modify: `errly-backend/src/main/resources/templates/auth/register.html`

- [ ] **Step 1: Adicionar estilos e botões OAuth no login.html**

Adicionar dentro do `<style>` do `login.html`, antes do fechamento `</style>`:

```css
        /* OAuth buttons */
        .oauth-divider {
            display: flex;
            align-items: center;
            gap: 12px;
            margin: 24px 0;
            color: var(--text-muted);
            font-size: 11px;
            font-family: var(--font-mono);
            text-transform: uppercase;
            letter-spacing: 0.8px;
        }
        .oauth-divider::before,
        .oauth-divider::after {
            content: '';
            flex: 1;
            height: 1px;
            background: var(--border);
        }
        .oauth-buttons {
            display: flex;
            flex-direction: column;
            gap: 10px;
        }
        .btn-oauth {
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
            width: 100%;
            padding: 10px;
            background: transparent;
            border: 1px solid var(--border);
            border-radius: 7px;
            color: var(--text);
            font-family: var(--font-ui);
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            text-decoration: none;
            transition: border-color 0.2s, background 0.2s;
        }
        .btn-oauth:hover {
            border-color: var(--border-hover);
            background: rgba(255,255,255,0.04);
        }
        .btn-oauth svg {
            width: 18px;
            height: 18px;
            flex-shrink: 0;
        }
```

Adicionar dentro do `.card`, após o `</form>` do formulário de login:

```html
            <div class="oauth-divider">ou continue com</div>
            <div class="oauth-buttons">
                <a href="/oauth2/authorization/google" class="btn-oauth">
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                        <path d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" fill="#4285F4"/>
                        <path d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" fill="#34A853"/>
                        <path d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l3.66-2.84z" fill="#FBBC05"/>
                        <path d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" fill="#EA4335"/>
                    </svg>
                    Google
                </a>
                <a href="/oauth2/authorization/github" class="btn-oauth">
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg" fill="currentColor">
                        <path d="M12 2C6.477 2 2 6.484 2 12.017c0 4.425 2.865 8.18 6.839 9.504.5.092.682-.217.682-.483 0-.237-.008-.868-.013-1.703-2.782.605-3.369-1.343-3.369-1.343-.454-1.158-1.11-1.466-1.11-1.466-.908-.62.069-.608.069-.608 1.003.07 1.531 1.032 1.531 1.032.892 1.53 2.341 1.088 2.91.832.092-.647.35-1.088.636-1.338-2.22-.253-4.555-1.113-4.555-4.951 0-1.093.39-1.988 1.029-2.688-.103-.253-.446-1.272.098-2.65 0 0 .84-.27 2.75 1.026A9.564 9.564 0 0112 6.844c.85.004 1.705.115 2.504.337 1.909-1.296 2.747-1.027 2.747-1.027.546 1.379.202 2.398.1 2.651.64.7 1.028 1.595 1.028 2.688 0 3.848-2.339 4.695-4.566 4.943.359.309.678.92.678 1.855 0 1.338-.012 2.419-.012 2.747 0 .268.18.58.688.482A10.019 10.019 0 0022 12.017C22 6.484 17.522 2 12 2z"/>
                    </svg>
                    GitHub
                </a>
            </div>
```

- [ ] **Step 2: Adicionar os mesmos estilos e botões no register.html**

Adicionar dentro do `<style>` do `register.html`, antes do fechamento `</style>`:

```css
        /* OAuth buttons */
        .oauth-divider {
            display: flex;
            align-items: center;
            gap: 12px;
            margin: 24px 0;
            color: var(--text-muted);
            font-size: 11px;
            font-family: var(--font-mono);
            text-transform: uppercase;
            letter-spacing: 0.8px;
        }
        .oauth-divider::before,
        .oauth-divider::after {
            content: '';
            flex: 1;
            height: 1px;
            background: var(--border);
        }
        .oauth-buttons {
            display: flex;
            flex-direction: column;
            gap: 10px;
        }
        .btn-oauth {
            display: flex;
            align-items: center;
            justify-content: center;
            gap: 10px;
            width: 100%;
            padding: 10px;
            background: transparent;
            border: 1px solid var(--border);
            border-radius: 7px;
            color: var(--text);
            font-family: var(--font-ui);
            font-size: 14px;
            font-weight: 500;
            cursor: pointer;
            text-decoration: none;
            transition: border-color 0.2s, background 0.2s;
        }
        .btn-oauth:hover {
            border-color: rgba(255,255,255,0.14);
            background: rgba(255,255,255,0.04);
        }
        .btn-oauth svg {
            width: 18px;
            height: 18px;
            flex-shrink: 0;
        }
```

Adicionar dentro do `.card`, após o `</form>` do formulário de registro:

```html
            <div class="oauth-divider">ou continue com</div>
            <div class="oauth-buttons">
                <a href="/oauth2/authorization/google" class="btn-oauth">
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg">
                        <path d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z" fill="#4285F4"/>
                        <path d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z" fill="#34A853"/>
                        <path d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l3.66-2.84z" fill="#FBBC05"/>
                        <path d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z" fill="#EA4335"/>
                    </svg>
                    Google
                </a>
                <a href="/oauth2/authorization/github" class="btn-oauth">
                    <svg viewBox="0 0 24 24" xmlns="http://www.w3.org/2000/svg" fill="currentColor">
                        <path d="M12 2C6.477 2 2 6.484 2 12.017c0 4.425 2.865 8.18 6.839 9.504.5.092.682-.217.682-.483 0-.237-.008-.868-.013-1.703-2.782.605-3.369-1.343-3.369-1.343-.454-1.158-1.11-1.466-1.11-1.466-.908-.62.069-.608.069-.608 1.003.07 1.531 1.032 1.531 1.032.892 1.53 2.341 1.088 2.91.832.092-.647.35-1.088.636-1.338-2.22-.253-4.555-1.113-4.555-4.951 0-1.093.39-1.988 1.029-2.688-.103-.253-.446-1.272.098-2.65 0 0 .84-.27 2.75 1.026A9.564 9.564 0 0112 6.844c.85.004 1.705.115 2.504.337 1.909-1.296 2.747-1.027 2.747-1.027.546 1.379.202 2.398.1 2.651.64.7 1.028 1.595 1.028 2.688 0 3.848-2.339 4.695-4.566 4.943.359.309.678.92.678 1.855 0 1.338-.012 2.419-.012 2.747 0 .268.18.58.688.482A10.019 10.019 0 0022 12.017C22 6.484 17.522 2 12 2z"/>
                    </svg>
                    GitHub
                </a>
            </div>
```

- [ ] **Step 3: Rodar todos os testes**

```bash
cd errly-backend && mvn test -q 2>&1 | tail -15
```

Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/resources/templates/auth/login.html \
        errly-backend/src/main/resources/templates/auth/register.html
git commit -m "adiciona botoes de login com google e github nas paginas de auth"
```

---

## Notas de configuração para testar manualmente

Para testar o fluxo OAuth em desenvolvimento, você precisa criar apps nos consoles dos provedores:

**Google:** https://console.cloud.google.com → APIs & Services → Credentials → OAuth 2.0 Client ID
- Authorized redirect URI: `http://localhost:8080/login/oauth2/code/google`

**GitHub:** https://github.com/settings/developers → OAuth Apps → New OAuth App
- Authorization callback URL: `http://localhost:8080/login/oauth2/code/github`

Depois, definir as variáveis de ambiente antes de subir o servidor:
```bash
export GOOGLE_CLIENT_ID=seu-client-id
export GOOGLE_CLIENT_SECRET=seu-client-secret
export GITHUB_CLIENT_ID=seu-client-id
export GITHUB_CLIENT_SECRET=seu-client-secret
```

A tabela `oauth_accounts` será criada automaticamente pelo Hibernate em dev (`ddl-auto: update`). Em produção, adicionar a migration manualmente ao script SQL.
