# LGPD Compliance — Design

**Data:** 2026-04-06
**Escopo:** Fase 1 (pré-lançamento) — requisitos técnicos obrigatórios antes de colocar o Errly em produção

---

## Contexto

O Errly é uma plataforma de error tracking B2B. Desenvolvedores instalam o SDK no próprio projeto e os erros são enviados para o Errly. Nesse modelo:

- **Errly** é o **operador** de dados (processor) — processa dados em nome dos clientes
- **Cliente do Errly** (o desenvolvedor) é o **controlador** (controller) — decide o que capturar e enviar
- **Usuários finais** do sistema do cliente são os **titulares** dos dados

O Errly atende clientes no mundo inteiro, portanto está sujeito à LGPD (Brasil) e GDPR (Europa). A responsabilidade primária de minimização de dados recai sobre o controlador, mas o operador deve adotar medidas técnicas adequadas.

---

## Abordagem: Compliance Faseado

O compliance é dividido em 3 fases para não bloquear o lançamento:

| Fase | Quando | O que cobre |
|---|---|---|
| **Fase 1** | Pré-lançamento | Exclusão de conta, retenção automática, mascaramento server-side |
| **Fase 2** | Pós-lançamento v1 | Exportação de dados, controle de captura por projeto, Política de Privacidade |
| **Fase 3** | Crescimento | Logs de auditoria, DPA formal, GDPR completo |

Este documento especifica a **Fase 1**. As fases 2 e 3 serão especificadas em docs separados.

---

## Dados Pessoais Armazenados (inventário)

### PostgreSQL
| Dado | Tabela | Campo |
|---|---|---|
| Email | `users` | `email` |
| Senha (bcrypt) | `users` | `passwordHash` |
| Emails de alerta | `project_alert_emails` | — |
| ID externo de assinatura | `subscriptions` | `externalSubscriptionId` |

### MongoDB
| Dado | Coleção | Campo |
|---|---|---|
| Bodies de request HTTP | `errors` | `inboundRequestBodies`, `outboundRequestBodies` |
| Corpo do mapa de request | `errors` | `request` |
| Stack traces | `errors` | `stacktrace`, `message` |
| Mensagens de exceção | `errors` | `message` |

---

## Fase 1 — Especificação Técnica

### 1. Exclusão de Conta

**Requisito LGPD:** Art. 18, IV — direito à eliminação dos dados pessoais.

**Endpoint:** `DELETE /account` (requer autenticação por sessão)

**Fluxo de exclusão (ordem garantida):**

1. Busca todos os `projects` do usuário autenticado
2. Para cada project:
   a. Apaga todos os `api_keys` do projeto
   b. Apaga todos os `errors` do projeto no MongoDB (`deleteByProjectId`)
3. Apaga todos os `projects`
4. Apaga a `subscription`
5. Apaga o `user`
6. Invalida a sessão HTTP

**Transações:** Os passos 3-5 ocorrem dentro de uma transação PostgreSQL. O MongoDB é apagado antes (passos 1-2) para garantir que, em caso de falha, o usuário ainda exista e possa tentar novamente.

**UI:** Página de configurações da conta com botão "Excluir minha conta". Ao clicar, abre modal de confirmação solicitando que o usuário digite o próprio email antes de confirmar. Após exclusão bem-sucedida, redireciona para `/auth/login` com mensagem de confirmação.

**Camada de use case:** `DeleteAccountUseCase` — recebe `userId`, executa o fluxo completo, retorna confirmação.

---

### 2. Retenção Automática de Dados (TTL)

**Requisito LGPD:** Art. 6°, III — princípio da necessidade; dados não devem ser mantidos além do necessário.

**Mecanismo:** Campo `expiresAt` (`Instant`) adicionado ao `ErrorDocument`. TTL index no MongoDB em `expiresAt` — o MongoDB apaga documentos automaticamente quando a data expira.

**Cálculo do `expiresAt`:**

```
expiresAt = lastSeenAt + retenção do plano
```

| Plano | Retenção |
|---|---|
| FREE | 7 dias |
| PRO | 30 dias |
| BUSINESS | 90 dias |

Os valores de retenção são definidos em `PlanLimits` (já existente no domínio).

**Atualização:** Toda vez que um error recebe um novo hit, `expiresAt` é recalculado com base no novo `lastSeenAt`. Errors ativos nunca expiram prematuramente.

**Mudança de plano:** Ao upgrade ou downgrade, um método `recalculateExpiresAt(userId)` no `ErrorDocumentRepositoryPort` atualiza o `expiresAt` de todos os errors dos projetos do usuário em bulk. O trigger é o use case responsável pela mudança de plano (a ser implementado quando a integração com provedor de pagamento for feita). Por ora, o recálculo pode ser chamado manualmente ou via endpoint admin.

**TTL Index:** Criado via `@Document` annotation ou migration script no MongoDB:
```javascript
db.errors.createIndex({ "expiresAt": 1 }, { expireAfterSeconds: 0 })
```

---

### 3. Mascaramento Server-side de Bodies

**Requisito LGPD:** Art. 6°, VII e VIII — segurança e prevenção; adotar medidas para proteger dados pessoais.

**Objetivo:** Última linha de defesa antes de persistir bodies no MongoDB. Complementa o mascaramento já existente no SDK Java (lado do cliente).

**Campos mascarados (lista fixa):**
```
password, senha, token, secret, apiKey, api_key,
authorization, cpf, cnpj, rg, cartao, card,
cvv, pan, ssn, credit_card
```

A comparação de nomes de campo é **case-insensitive**.

**Comportamento:**
- Body JSON com campo na lista → valor substituído por `"[MASKED]"`
- Body não-JSON → substituído por `"[non-JSON body omitted]"`
- Body `null` ou vazio → mantido como está

**Exemplo:**
```json
// entrada
{ "email": "user@example.com", "password": "abc123", "cpf": "123.456.789-00" }

// salvo no Mongo
{ "email": "user@example.com", "password": "[MASKED]", "cpf": "[MASKED]" }
```

**Campos afetados no `ErrorDocument`:**
- `inboundRequestBodies` (List<String>) — cada item é mascarado individualmente
- `outboundRequestBodies` (List<String>) — idem
- `request.inboundBody` e `request.outboundBody` (campos dentro do Map)

**Onde fica no código:** `BodyMaskingService` (novo, em `application/service/`) chamado dentro de `IngestErrorUseCase` antes do `save()`.

**Limitação conhecida e documentada:** Stack traces e mensagens de exceção (`stacktrace`, `message`) não são mascarados — são texto livre sem estrutura chave-valor. A responsabilidade de não logar dados sensíveis em mensagens de exceção é do controlador (cliente do Errly). Scrubbing por regex de padrões conhecidos (CPF, email, cartão) será considerado na Fase 2.

---

## O que está Fora de Escopo nesta Fase

Documentado para implementação futura:

### Fase 2 (pós-lançamento)
- **Exportação de dados** — endpoint `GET /account/export` retornando JSON com todos os dados do usuário (portabilidade, art. 18 LGPD)
- **Controle de mascaramento por projeto** — dashboard para o cliente configurar campos extras a mascarar além da lista default
- **Scrubbing de stack traces** — regex para detectar CPF, email, cartão em texto livre
- **Política de Privacidade** — documento legal publicado no site descrevendo dados coletados, finalidade, retenção e direitos dos titulares

### Fase 3 (crescimento)
- **Logs de auditoria** — registro de quem acessou quais dados e quando (requisito enterprise e GDPR)
- **DPA (Data Processing Agreement)** — contrato formal de processamento de dados para clientes europeus (GDPR art. 28)
- **GDPR adaptações** — consentimento explícito, base legal documentada, notificação de breach em 72h

---

## Responsabilidade Compartilhada (modelo operador/controlador)

O Errly, como operador, aplica medidas técnicas razoáveis (mascaramento de campos conhecidos, retenção por plano, exclusão de conta). A responsabilidade pela minimização de dados além dessas medidas recai sobre o controlador (cliente do Errly), que deve:

- Configurar `errly.maskFields` no SDK para campos específicos do seu domínio
- Não incluir dados pessoais desnecessários em mensagens de exceção
- Assegurar que os dados enviados ao Errly são necessários para o propósito de debug

Essa divisão de responsabilidade será explicitada nos Termos de Uso e DPA (Fase 2/3).
