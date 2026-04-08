# OAuth2 Login — Google e GitHub

**Data:** 2026-04-08

## Contexto

O Errly possui autenticação por formulário (email/senha) com sessão HTTP, usando Spring Security e Spring Boot 3.2. O objetivo é adicionar login via Google e GitHub, com vinculação automática de contas pelo email.

## Decisões

- Usuário com conta email/senha que tenta login via OAuth com o mesmo email: as contas são **vinculadas automaticamente**.
- Após login OAuth, redirecionar para `/dashboard` (mesmo comportamento do login por formulário).
- Não há fluxo de "esqueci minha senha" no sistema — sem impacto.

## Abordagem

Spring OAuth2 Client (`spring-boot-starter-oauth2-client`) com `OAuth2UserService` customizado. O Spring gerencia redirects, troca de tokens e sessão. O serviço customizado implementa a lógica de vinculação de contas.

---

## Modelo de dados

### Alteração em `users`

Tornar `passwordHash` nullable. Usuários OAuth ficam com `passwordHash = null`; usuários existentes com email/senha não são afetados.

### Nova tabela `oauth_accounts`

| Coluna        | Tipo    | Descrição                              |
|---------------|---------|----------------------------------------|
| `id`          | UUID PK |                                        |
| `user_id`     | FK      | Referência para `users.id`             |
| `provider`    | VARCHAR | `GOOGLE` ou `GITHUB`                   |
| `provider_id` | VARCHAR | ID único retornado pelo provedor       |

Constraint: `UNIQUE(provider, provider_id)`

---

## Fluxo de autenticação

1. Usuário clica em "Entrar com Google/GitHub" → Spring redireciona para o provedor.
2. Após autorização, provedor retorna para `/login/oauth2/code/{provider}`.
3. `OAuthUserService` (Spring Security) chama `OAuthLoginUseCase` com `(email, provider, provider_id)`:
   - Busca em `oauth_accounts` por `(provider, provider_id)` → encontrou: login direto.
   - Busca em `users` por email → encontrou: cria `oauth_account`, vincula à conta existente.
   - Não encontrou: cria `User` (passwordHash=null) + `Subscription` + `oauth_account`.
4. Usuário autenticado na sessão → redireciona para `/dashboard`.

---

## Componentes

### `OAuthLoginUseCase`
Use case novo seguindo o padrão existente. Recebe `(email, provider, providerId)` e retorna o `User` autenticado. Contém toda a lógica de vinculação e criação de conta.

### `OAuthAccount` (entidade JPA)
Nova entidade mapeando a tabela `oauth_accounts`.

### `OAuthAccountRepository` / `JpaOAuthAccountRepository`
Port + adapter para persistência de `OAuthAccount`, seguindo o padrão existente.

### `ErrlyOAuth2UserService`
Implementa `OAuth2UserService<OAuth2UserRequest, OAuth2User>`. Extrai email e provider_id do provedor, chama `OAuthLoginUseCase`, e retorna um `UserDetails`-compatible principal para o Spring Security.

### `SecurityConfig` (alteração)
Adicionar `.oauth2Login()` ao `filterChain` existente, registrando `ErrlyOAuth2UserService` e configurando redirect para `/dashboard`.

---

## Configuração

### `pom.xml`
Adicionar dependência:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-client</artifactId>
</dependency>
```

### `application.yml`
```yaml
spring:
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: ${GOOGLE_CLIENT_ID}
            client-secret: ${GOOGLE_CLIENT_SECRET}
            scope: email, profile
          github:
            client-id: ${GITHUB_CLIENT_ID}
            client-secret: ${GITHUB_CLIENT_SECRET}
            scope: user:email
```

---

## UI

- Página `/auth/login`: adicionar botões "Entrar com Google" e "Entrar com GitHub" apontando para `/oauth2/authorization/google` e `/oauth2/authorization/github`.
- Página `/auth/register`: mesmos botões (mesma URL, o Spring cuida do fluxo completo).

---

## Fora do escopo

- Desvinculação de provedores OAuth.
- Fluxo de "esqueci minha senha" para contas OAuth.
- Login com outros provedores (ex: Microsoft, Apple).
