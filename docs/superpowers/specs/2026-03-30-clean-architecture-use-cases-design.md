# Clean Architecture: Migração para Use Cases — errly-backend

**Data:** 2026-03-30
**Escopo:** `errly-backend` apenas (`errly-java` excluído por ser SDK sem lógica de domínio)

---

## Motivação

A arquitetura atual concentra regras de negócio em services Spring (`@Service`), com alguns controllers acessando repositórios diretamente. A migração para Clean Architecture com use cases visa:

- Uma responsabilidade por classe (um use case = um fluxo)
- Domínio isolado de infraestrutura via inversão de dependência
- Testabilidade unitária clara por use case
- Controllers e boundaries sem lógica de negócio

---

## Estrutura de Pacotes

```
io.errly.backend
├── boundaries/          ← era api/ — entrada externa via API key
├── controllers/         ← era web/ — endpoints autenticados por sessão
├── application/
│   └── usecase/
│       ├── auth/
│       ├── project/
│       ├── ingestion/
│       ├── subscription/
│       ├── alert/
│       └── dashboard/
├── domain/
│   ├── entity/          ← era domain/ — entidades JPA
│   └── port/            ← interfaces de repositório (nova camada)
├── infrastructure/
│   ├── persistence/     ← implementações JPA dos repositórios
│   ├── email/           ← EmailService
│   ├── llm/             ← StubLlmService
│   ├── alert/           ← AlertRateLimiter
│   └── scheduler/       ← SubscriptionResetService
├── config/
└── exception/
```

---

## Convenção de Use Case

Cada use case segue o mesmo contrato sem exceção:

```java
@Component
public class RegisterUserUseCase {

    private final UserRepositoryPort userRepository;
    private final SubscriptionRepositoryPort subscriptionRepository;

    public RegisterUserUseCase(UserRepositoryPort userRepository,
                               SubscriptionRepositoryPort subscriptionRepository) {
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    public record Input(String email, String password) {}
    public record Output(String userId, String email) {}

    public Output execute(Input input) { ... }
}
```

**Regras:**
- Uma classe, um método `execute(Input) → Output`
- `Input` e `Output` são records aninhados na própria classe
- Dependências injetadas via constructor (sem `@Autowired` em campo)
- Sem lógica Spring dentro do use case (exceto `@Component` na classe)
- Use cases não chamam outros use cases — lógica compartilhada vai para o domínio

---

## Portas de Domínio (`domain/port/`)

As interfaces Spring Data JPA saem do domínio. O domínio define interfaces puras; a infraestrutura as implementa:

```java
// domain/port/UserRepositoryPort.java
public interface UserRepositoryPort {
    Optional<User> findByEmail(String email);
    User save(User user);
}

// infrastructure/persistence/JpaUserRepository.java
@Repository
public class JpaUserRepository implements UserRepositoryPort {
    private final SpringUserJpaRepository jpa;
    ...
}
```

Portas necessárias:
- `UserRepositoryPort`
- `ProjectRepositoryPort`
- `ErrorDocumentRepositoryPort`
- `SubscriptionRepositoryPort`
- `ApiKeyRepositoryPort`

---

## Mapeamento de Use Cases

### `application/usecase/auth/`
| Use Case | Origem |
|---|---|
| `RegisterUserUseCase` | `AuthService.register()` |
| `AuthenticateUserUseCase` | `AuthService.authenticate()` |

### `application/usecase/project/`
| Use Case | Origem |
|---|---|
| `CreateProjectUseCase` | `ProjectService.createProject()` |
| `ListUserProjectsUseCase` | `ProjectService.getProjectsForUser()` |
| `UpdateAlertSettingsUseCase` | `ProjectAlertController` (lógica estava no controller) |

### `application/usecase/ingestion/`
| Use Case | Origem |
|---|---|
| `IngestErrorUseCase` | `ErrorIngestionService.ingest()` + validação de API key e subscription lookup que estavam no `ErrorIngestionController` |

### `application/usecase/subscription/`
| Use Case | Origem |
|---|---|
| `EnforceSubscriptionLimitUseCase` | `SubscriptionService.incrementAndEnforce()` |
| `ResetSubscriptionPeriodsUseCase` | `SubscriptionResetService.resetExpiredPeriods()` |

### `application/usecase/alert/`
| Use Case | Origem |
|---|---|
| `SendNewErrorAlertUseCase` | `AlertService.onNewError()` |
| `SendSpikeAlertUseCase` | `AlertService.onSpike()` |

### `application/usecase/dashboard/`
| Use Case | Origem |
|---|---|
| `GetDashboardUseCase` | `DashboardController` (lógica estava no controller) |
| `GetErrorDetailUseCase` | `DashboardController.GET /errors/{id}` |

---

## Infraestrutura (sem virar use case)

| Classe | Destino | Motivo |
|---|---|---|
| `EmailService` | `infrastructure/email/` | Suporte técnico, não fluxo de negócio |
| `LlmService` (interface) | `domain/port/` | Porta de saída do domínio |
| `StubLlmService` | `infrastructure/llm/` | Implementação de infraestrutura |
| `AlertRateLimiter` | `infrastructure/alert/` | Mecanismo técnico de rate limiting |
| `PlanLimits` | `domain/` | Regra de domínio pura sem dependências |
| `SubscriptionResetService` | `infrastructure/scheduler/` | Scheduling é responsabilidade de infraestrutura |

---

## Estratégia de Testes

Os testes unitários existentes são a rede de segurança da refatoração. Fluxo por use case:

1. Criar o use case
2. Migrar/ajustar os testes unitários do use case correspondente — mantendo toda lógica de validação, apenas ajustando o alvo (use case em vez de service)
3. Confirmar que os testes passam
4. Avançar para o próximo use case

Nenhuma lógica de teste é removida. O objetivo é cobertura equivalente à atual, agora exercendo os use cases diretamente com mocks das portas (`domain/port/`).

---

## O que NÃO muda

- Comportamento externo dos endpoints (controllers e boundaries mantêm as mesmas rotas e contratos HTTP)
- Entidades JPA (`domain/entity/`)
- `config/` e `exception/`
- `errly-java`
