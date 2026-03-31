# Security Audit — Errly Backend

**Data:** 2026-03-31  
**Abordagem:** Revisão por superfície de ataque  
**Escopo:** `errly-backend` — Spring Boot + PostgreSQL + MongoDB  
**Resultado esperado:** Relatório de vulnerabilidades + plano de implementação das correções

---

## Superfícies de ataque

O sistema tem 4 superfícies distintas:

- **S1** — Endpoint público de ingestão (`POST /api/errors`)
- **S2** — Autenticação e gestão de sessão (`/auth/*`)
- **S3** — Dashboard autenticado e IDOR (`/dashboard`, `/errors/{id}`, `/projects/*`)
- **S4** — Configuração e dados sensíveis (`application.yml`, logs)

---

## S1 — Endpoint público de ingestão

### VUL-01 — Ausência de rate limiting por IP e por API key
**Severidade:** Crítico  
**Arquivo:** `ErrorIngestionBoundary.java`  
**Descrição:** Não há controle de frequência por IP ou por API key. O limite mensal de subscription bloqueia após N erros no mês, mas não protege contra rajadas (burst). Um atacante com key válida pode saturar o sistema com milhares de requests por segundo.  
**Correção:** Implementar rate limiting com `bucket4j` ou Spring Boot `RateLimiter` — limite por API key (ex: 100 req/min) e por IP (ex: 300 req/min).

### VUL-02 — Payload sem validação de schema
**Severidade:** Crítico  
**Arquivo:** `IngestErrorUseCase.java:61`  
**Descrição:** Cast direto `((Number) payload.get("topLine")).intValue()` sem null check. Se `topLine` for nulo ou tipo incorreto, lança `NullPointerException`/`ClassCastException` não tratada — retorna 500 expondo stack trace interno. Nenhum campo obrigatório é validado antes do processamento.  
**Correção:** Criar um DTO `IngestErrorRequest` com anotações `@NotNull`, `@NotBlank`, `@Valid` para substituir o `Map<String, Object>` no controller. Adicionar `@ExceptionHandler` global para retornar 400 em falhas de desserialização.

### VUL-03 — Log de payload completo com dados sensíveis
**Severidade:** Alto  
**Arquivo:** `ErrorIngestionBoundary.java:64`  
**Descrição:** `log.info("INGEST payload: {}", payload)` loga o payload inteiro, incluindo `inboundBody` e `outboundBody` que podem conter tokens de autenticação, senhas, dados de cartão de outros sistemas.  
**Correção:** Remover o log ou substituir por log estruturado sem os campos de body (logar apenas `projectId`, `topClass`, `topMethod`).

### VUL-04 — Request bodies armazenados sem limite de tamanho
**Severidade:** Médio  
**Arquivo:** `IngestErrorUseCase.java`, `ErrorDocument.java`  
**Descrição:** `inboundRequestBodies` e `outboundRequestBodies` crescem indefinidamente no MongoDB. Atacante pode enviar bodies de vários MB repetidamente, causando esgotamento de storage.  
**Correção:** Truncar bodies acima de um limite configurável (ex: 10KB) antes de armazenar. Limitar a lista a no máximo `BODY_WINDOW_SIZE` entradas.

---

## S2 — Autenticação e gestão de sessão

### VUL-05 — CSRF desabilitado globalmente
**Severidade:** Alto  
**Arquivo:** `SecurityConfig.java:18`  
**Descrição:** `.csrf(csrf -> csrf.disable())` desabilita proteção CSRF para toda a aplicação. Sites maliciosos podem induzir o browser de um usuário autenticado a enviar requisições mutantes (`POST /projects`, `PATCH /projects/{id}/alerts`) sem o conhecimento do usuário.  
**Correção:** Reabilitar CSRF. O Thymeleaf injeta o token automaticamente em formulários `th:action`. Para os endpoints REST (`/api/errors`, `/projects/{id}/alerts`), usar `csrf().ignoringRequestMatchers("/api/errors")` — o endpoint de ingestão é autenticado por API key, não por sessão.

### VUL-06 — Sem proteção contra brute force no login
**Severidade:** Alto  
**Arquivo:** `SecurityConfig.java`, `AuthController.java`  
**Descrição:** `/auth/login` não tem rate limiting, lockout após tentativas falhas, ou captcha. Atacante pode tentar senhas indefinidamente.  
**Correção:** Implementar rate limiting por IP no endpoint `/auth/login` (ex: 10 tentativas/min) usando `bucket4j` ou um `HandlerInterceptor`. Opcionalmente, adicionar lockout temporário após N falhas consecutivas.

### VUL-07 — Sem validação de senha e email no registro
**Severidade:** Médio  
**Arquivo:** `AuthController.java:30`, `RegisterUserUseCase.java`  
**Descrição:** Qualquer string é aceita como senha, incluindo string vazia. Email não é validado como formato válido.  
**Correção:** Validar no `RegisterUserUseCase`: email com `jakarta.validation.constraints.Email`, senha com mínimo de 8 caracteres e pelo menos um número ou caractere especial.

### VUL-08 — Session cookie sem flags de segurança explícitas
**Severidade:** Baixo  
**Arquivo:** `application.yml`  
**Descrição:** `SameSite`, `Secure` e `HttpOnly` não estão configurados explicitamente. Em produção sem HTTPS, o session cookie trafega em claro.  
**Correção:** Adicionar em `application.yml`:
```yaml
server:
  servlet:
    session:
      cookie:
        http-only: true
        secure: true
        same-site: strict
```

---

## S3 — Dashboard autenticado e IDOR

### VUL-09 — IDOR em `/errors/{id}` — sem verificação de ownership
**Severidade:** Crítico  
**Arquivo:** `DashboardController.java:36`, `GetErrorDetailUseCase.java`  
**Descrição:** `GetErrorDetailUseCase` busca o `ErrorDocument` pelo ID sem verificar se o documento pertence a um projeto do usuário autenticado. Qualquer usuário logado pode ver erros de outros usuários passando o ID correto na URL.  
**Correção:** Modificar `GetErrorDetailUseCase.Input` para incluir `userId`. Na use case, após buscar o documento, verificar se `doc.getProjectId()` pertence a um projeto do `userId`. Retornar 404 se não pertencer (não 403 — não revelar existência).

### VUL-10 — IDOR em `/dashboard?projectId=X`
**Severidade:** Alto  
**Arquivo:** `DashboardController.java:24`, `GetDashboardUseCase.java:72`  
**Descrição:** O `projectId` do query param é usado diretamente para buscar erros sem verificar se pertence ao usuário autenticado. Um usuário pode ver erros de projetos alheios.  
**Correção:** Em `GetDashboardUseCase`, verificar se o `activeProjectId` está na lista `projects` do usuário antes de buscar os erros. A lista já é filtrada por `userId` — basta cruzar.

### VUL-11 — Enumeração de IDs MongoDB facilita IDOR
**Severidade:** Médio  
**Arquivo:** `ErrorDocument.java`  
**Descrição:** MongoDB ObjectIds têm timestamp embutido nos primeiros 4 bytes — IDs gerados próximos no tempo são próximos em valor. Combinado com VUL-09, facilita enumeração de documentos recém-criados por outros usuários.  
**Correção:** A correção primária é VUL-09 (ownership check). Como defesa adicional, gerar IDs aleatórios com `UUID.randomUUID().toString()` em vez de usar o ObjectId padrão do MongoDB.

### VUL-12 — Resposta 404 em vez de 403 vaza existência de projetos
**Severidade:** Baixo  
**Arquivo:** `ProjectAlertBoundary.java:38`  
**Descrição:** `IllegalArgumentException` (projeto não encontrado) retorna 404, mas `SecurityException` (projeto existe mas pertence a outro usuário) retorna 403. Isso permite distinguir "projeto não existe" de "projeto existe mas não é seu".  
**Correção:** Retornar 404 para ambos os casos — não revelar existência de recursos de outros usuários.

---

## S4 — Configuração e dados sensíveis

### VUL-13 — Credenciais hardcoded no `application.yml`
**Severidade:** Crítico  
**Arquivo:** `application.yml:5-6,17`  
**Descrição:** Senha do Gmail `"rgpi pktx mcls rvik"`, usuário/senha do PostgreSQL `errly/errly` em texto claro no repositório. Qualquer pessoa com acesso ao repo tem acesso às credenciais reais.  
**Correção:** Substituir por variáveis de ambiente:
```yaml
spring:
  datasource:
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
  mail:
    password: ${MAIL_PASSWORD}
```
Revogar imediatamente as credenciais atuais (app password do Gmail e senha do banco).

### VUL-14 — `ddl-auto: update` em produção
**Severidade:** Alto  
**Arquivo:** `application.yml:8`  
**Descrição:** O Hibernate modifica o schema automaticamente a cada startup. Um bug em uma entidade pode alterar ou dropar colunas silenciosamente em produção.  
**Correção:** Mudar para `ddl-auto: validate` em produção. Adotar Flyway para gerenciar migrações de schema de forma explícita e versionada.

### VUL-15 — Ausência de perfis de ambiente
**Severidade:** Médio  
**Arquivo:** `application.yml`  
**Descrição:** Não existem perfis `dev`/`prod`. Toda configuração sensível fica no arquivo default commitado, tornando impossível ter configurações distintas por ambiente sem alterar o arquivo no repositório.  
**Correção:** Criar `application-dev.yml` (valores locais para desenvolvimento) e `application-prod.yml` (usa variáveis de ambiente). Ativar com `-Dspring.profiles.active=prod` em produção.

### VUL-16 — Headers de segurança HTTP ausentes
**Severidade:** Médio  
**Arquivo:** `SecurityConfig.java`  
**Descrição:** `Content-Security-Policy` e `Strict-Transport-Security` não estão configurados. Relevante para as páginas Thymeleaf que renderizam dados externos (stacktraces, mensagens de exceção de outros sistemas).  
**Correção:** Adicionar no `SecurityConfig`:
```java
http.headers(headers -> headers
    .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'"))
    .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true).maxAgeInSeconds(31536000))
);
```

---

## Resumo consolidado

| ID | Superfície | Severidade | Título |
|---|---|---|---|
| VUL-01 | S1 | Crítico | Ausência de rate limiting |
| VUL-02 | S1 | Crítico | Payload sem validação de schema |
| VUL-09 | S3 | Crítico | IDOR em `/errors/{id}` |
| VUL-13 | S4 | Crítico | Credenciais hardcoded |
| VUL-03 | S1 | Alto | Log de payload com dados sensíveis |
| VUL-05 | S2 | Alto | CSRF desabilitado |
| VUL-06 | S2 | Alto | Brute force no login |
| VUL-10 | S3 | Alto | IDOR no dashboard por projectId |
| VUL-14 | S4 | Alto | `ddl-auto: update` em produção |
| VUL-04 | S1 | Médio | Request bodies sem limite de tamanho |
| VUL-07 | S2 | Médio | Sem validação de senha/email |
| VUL-11 | S3 | Médio | Enumeração de IDs MongoDB |
| VUL-15 | S4 | Médio | Ausência de perfis de ambiente |
| VUL-16 | S4 | Médio | Headers de segurança HTTP ausentes |
| VUL-08 | S2 | Baixo | Session cookie sem flags de segurança |
| VUL-12 | S3 | Baixo | 404 vs 403 vaza existência de projetos |

**Total: 4 Críticos · 5 Altos · 5 Médios · 2 Baixos**

---

## Próximo passo

Implementar correções em ordem de severidade, agrupadas por superfície para minimizar contexto switching. Ver plano de implementação em `docs/superpowers/plans/`.
