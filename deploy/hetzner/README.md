# Deploy na Hetzner

Este fluxo testa o `errly-backend`, gera o `jar`, monta o `.env` a partir dos GitHub Secrets e so depois publica em `/opt/errly` no servidor, reiniciando a aplicacao com `docker compose`.

## Secrets do GitHub

Configure estes secrets no environment `production`:

- `HETZNER_HOST`
- `HETZNER_USERNAME`
- `HETZNER_PASSWORD`
- `DB_URL`
- `DB_USERNAME`
- `DB_PASSWORD`
- `MONGO_URI`
- `APP_BASE_URL`
- `SESSION_COOKIE_SECURE`
- `JPA_DDL_AUTO`
- `RABBITMQ_PASSWORD`
- `MAIL_HOST`
- `MAIL_PORT`
- `MAIL_USERNAME`
- `MAIL_PASSWORD`
- `GOOGLE_CLIENT_ID`
- `GOOGLE_CLIENT_SECRET`
- `GH_CLIENT_ID`
- `GH_CLIENT_SECRET`
- `ERRLY_TELEGRAM_ENABLED`
- `ERRLY_TELEGRAM_BOT_TOKEN`
- `ERRLY_TELEGRAM_BOT_USERNAME`
- `ERRLY_TELEGRAM_BASE_URL`
- `ERRLY_LLM_ENABLED`
- `ERRLY_LLM_PROVIDER`
- `ERRLY_LLM_MODEL`
- `ERRLY_LLM_BASE_URL`
- `OPENAI_API_KEY`
- `ERRLY_LLM_TIMEOUT_MILLIS`
- `ERRLY_LLM_MAX_INPUT_CHARS`
- `GRAFANA_ADMIN_USER`
- `GRAFANA_ADMIN_PASSWORD`

## Pre requisitos no servidor

O servidor precisa ter:

- `docker`
- plugin `docker compose`
- diretorio `/opt/errly`

O compose de producao agora sobe um `RabbitMQ` persistente no mesmo host para o fluxo de ingestao de erros. A porta AMQP nao precisa ficar exposta publicamente; o backend conversa com o broker pela rede interna do compose usando os defaults `RABBITMQ_HOST=rabbitmq`, `RABBITMQ_PORT=5672` e `RABBITMQ_USERNAME=errly`. Em producao, voce precisa configurar como secret apenas `RABBITMQ_PASSWORD`.

O mesmo compose tambem sobe `Grafana`, `Loki` e `Alloy` para observabilidade de logs:

- `Loki` armazena os logs localmente no host Docker
- `Alloy` coleta os logs dos containers via Docker socket e envia para o Loki
- `Grafana` fica exposto apenas em `127.0.0.1:3000`, entao o acesso externo deve ser feito por tunel SSH

## Como funciona

1. O GitHub Actions executa `mvn test` em `errly-backend` e, em paralelo, instala os snapshots de `errly-java` antes de rodar `mvn test` em `errly-test`.
2. Se os dois jobs de teste passarem, o workflow gera o `jar` com Maven.
3. O workflow gera o arquivo `.env` usando os secrets do environment `production`.
4. O workflow envia `app.jar`, `Dockerfile`, `docker-compose.yml`, `.env` e as configuracoes de observabilidade para `/opt/errly`.
5. O servidor executa `docker compose up -d --build --remove-orphans`.

## Acesso ao Grafana

Depois do deploy, abra um tunel SSH a partir da sua maquina:

```bash
ssh -L 3000:127.0.0.1:3000 SEU_USUARIO@SEU_IP_HETZNER
```

Com a sessao aberta, acesse no navegador:

```text
http://localhost:3000
```

O datasource `Loki` ja fica provisionado automaticamente.
