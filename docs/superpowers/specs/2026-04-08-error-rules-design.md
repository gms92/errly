# Error Rules — Ignorar e Resolver Erros

**Data:** 2026-04-08

## Contexto

O `ErrlyExceptionHandler` captura todos os erros da aplicação do cliente sem filtro. Isso faz com que erros esperados (validações, bad requests) apareçam no dashboard junto com bugs reais, poluindo a experiência. A solução não é filtrar na lib — é capturar tudo e deixar o cliente decidir o que não quer mais ver, diretamente no dashboard.

## Objetivo

Permitir que o cliente marque um erro com duas ações:

- **Ignorar** — "não me interessa, é comportamento esperado". O erro some do dashboard e novas ocorrências são descartadas silenciosamente.
- **Resolvido** — "corrigi na minha app, não vai mais aparecer". O erro some do dashboard, mas se uma nova ocorrência chegar, o cliente recebe um email de alerta e o erro volta ao estado ativo.

## Modelo de dados

Nova entidade `ErrorRule` no PostgreSQL:

| campo | tipo | descrição |
|-------|------|-----------|
| `id` | String (UUID) | PK |
| `projectId` | String | projeto ao qual a regra pertence |
| `exceptionClass` | String | ex: `java.lang.IllegalArgumentException` |
| `requestUri` | String | campo `endpoint` do `RequestContext` — ex: `/api/users` |
| `status` | Enum `IGNORED \| RESOLVED` | estado da regra |
| `createdAt` | Instant | data de criação |

Unique constraint em `(projectId, exceptionClass, requestUri)` — uma regra por assinatura por projeto.

A **assinatura** de um erro é a combinação `(exceptionClass, requestUri)`. Esses dois campos já existem no `ErrorDocument` — `exceptionClass` direto, `requestUri` via `request["endpoint"]`.

## Fluxo de ingestão

`IngestErrorUseCase` ganha uma checagem no início, antes do save:

```
1. Extrair assinatura: exceptionClass + request.endpoint do payload
2. Buscar ErrorRule por (projectId, exceptionClass, requestUri)
3. Se IGNORED  → descartar silenciosamente, retornar sem salvar
4. Se RESOLVED → enviar email "erro marcado como resolvido voltou", deletar a regra, continuar salvando normalmente
5. Se null     → continuar normalmente
```

O email de "voltou" reutiliza `EmailNotificationPort` com um novo template.

## Novos ports

`ErrorRuleRepositoryPort`:
- `findBySignature(projectId, exceptionClass, requestUri): Optional<ErrorRule>`
- `findAllByProjectId(projectId): List<ErrorRule>`
- `save(ErrorRule): ErrorRule`
- `deleteById(String id)`

## Novos use cases

- `IgnoreErrorUseCase(errorDocumentId, projectId)` — busca o `ErrorDocument`, extrai a assinatura, salva/sobrescreve regra como `IGNORED`
- `ResolveErrorUseCase(errorDocumentId, projectId)` — igual, mas `RESOLVED`

Ambos fazem upsert: se já existe uma regra para aquela assinatura, atualiza o status; se não existe, cria.

## Novos endpoints

```
POST /errors/{id}/ignore   → chama IgnoreErrorUseCase, redireciona para /dashboard
POST /errors/{id}/resolve  → chama ResolveErrorUseCase, redireciona para /dashboard
```

Autenticados via Spring Security. O `projectId` é derivado do `ErrorDocument` buscado pelo `id`.

## Dashboard

**Filtragem:** `GetDashboardUseCase` carrega todas as regras do projeto via `findAllByProjectId`, constrói um set de assinaturas filtradas, e exclui da lista de erros retornada qualquer `ErrorDocument` cuja assinatura bata com uma regra `IGNORED` ou `RESOLVED`.

**UI:** cada card de erro ganha dois botões — "Ignorar" e "Resolvido". Clicar em qualquer um abre um modal de confirmação antes de submeter o formulário.

## O que não está no escopo

- Filtro por rota específica além da URI exata (pattern matching, wildcards)
- Listagem de erros ignorados/resolvidos para consulta posterior
- Configuração na lib `errly-java` (nenhuma mudança necessária lá)
