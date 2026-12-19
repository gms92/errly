# Errly

Error monitoring for Java applications, with a Spring Boot SDK and a web dashboard for investigating failures.

Errly captures exceptions and HTTP context, groups recurring errors, and helps developers investigate where a failure happened and whether it has returned after being resolved. This repository contains the monitoring backend, the Java SDK, and a capture verification harness for Spring Boot 2 and 3.

[Run locally](#run-locally) · [Integrate the SDK](#integrate-the-sdk) · [Architecture](#architecture) · [Tests](#tests) · [Documentation](#documentation)

## What it does

- **Capture errors:** Spring integrations for exception handling, outbound HTTP clients, and uncaught JVM exceptions.
- **Investigate context:** stack traces, source locations, request metadata, and optional inbound and outbound body capture with configurable masking.
- **Track recurring failures:** occurrence counts, recent activity, and actions to ignore, resolve, or reopen errors.
- **Notify developers:** email alerts and optional Slack, Discord, and Telegram integrations for new errors, spikes, and resolved errors that return.
- **Manage accounts and projects:** project API keys, subscription quotas, retention rules, and optional Stripe billing.
- **Assist investigation:** optional LLM analysis through an OpenAI integration. Core local setup does not require an API key for an LLM provider.

## Architecture

```mermaid
flowchart LR
    App[Java application] --> SDK[Errly Java SDK]
    SDK -->|HTTP + project API key| API[Error ingestion API]
    API -->|Publisher confirmation| Rabbit[(RabbitMQ)]
    Rabbit --> Worker[Ingestion use case]
    Rabbit -->|Rejected messages| DLQ[(Dead-letter queue)]
    Worker --> Mongo[(MongoDB: error documents)]
    Worker --> PG[(PostgreSQL: accounts and subscriptions)]
    Worker --> Alerts[Alert integrations]
    Worker --> LLM[Optional LLM analysis]
    UI[Thymeleaf dashboard] --> Queries[Dashboard use cases]
    Queries --> Mongo
    Queries --> PG
```

This diagram shows the **error ingestion** path. Tracked-method events use a separate endpoint and currently execute their ingestion use case directly.

### Design decisions and tradeoffs

| Decision | Purpose and boundary |
| --- | --- |
| Use cases and domain ports | Application behavior is separated from HTTP boundaries and infrastructure adapters. External services can be replaced in tests. |
| PostgreSQL and MongoDB | Accounts, projects, API keys, and subscriptions use relational storage; error documents and captured context use document storage. Operating the system requires both databases. |
| RabbitMQ for error ingestion | The API waits for a broker acknowledgement before returning `202 Accepted`; processing happens in a consumer. Acceptance does not mean processing has completed. Broker publishing failures return `503`. |
| Durable queues and a dead-letter queue | Rejected messages can be inspected separately. This does not provide exactly-once processing or automatic dead-letter replay. |
| Asynchronous SDK transport | Error reporting runs on a background executor. Transport failures are swallowed to avoid propagating them to the monitored application; the SDK does not provide persistent buffering or delivery retries. |
| Separate Spring Boot modules | Boot 2 and Boot 3 integrations share core transport and Spring primitives while keeping their framework-specific auto-configuration separate. |

### Stack

| Area | Technologies |
| --- | --- |
| Backend and dashboard | Java 17, Spring Boot 3.2, Spring Security, Thymeleaf |
| Persistence | PostgreSQL 16, Spring Data JPA, Liquibase; MongoDB 7, Spring Data MongoDB |
| Messaging | RabbitMQ 3.13, Spring AMQP |
| Java SDK | Core transport targeting Java 11; Spring Boot 2.7 and 3.2 integrations |
| Testing | JUnit 5, Mockito, Spring Boot Test, Testcontainers, WireMock |
| Operations | Docker Compose, GitHub Actions, Hetzner deployment; Grafana, Loki, Alloy for deployment logs |

## Run locally

### Prerequisites

- JDK 17 or later.
- Maven 3.9 or later installed locally; this repository does not include a Maven wrapper.
- Docker with the Docker Compose plugin.
- Access to this repository.

Commands below start the databases and broker in Docker and run the backend on the host. Run them from the repository root.

```bash
git clone https://github.com/gms92/errly.git
cd errly
docker compose up -d
```

Start the backend with the development profile and local RabbitMQ settings:

```bash
mvn -f errly-backend/pom.xml spring-boot:run "-Dspring-boot.run.profiles=dev" "-Dspring-boot.run.arguments=--spring.rabbitmq.host=localhost --spring.rabbitmq.password=errly --app.base-url=http://localhost:8080 --server.address=127.0.0.1 --spring.jpa.hibernate.ddl-auto=validate"
```

The explicit RabbitMQ host and password are necessary because the default backend configuration targets a Docker-network broker. Liquibase applies the relational schema; the command keeps Hibernate in validation mode.

Open **[http://localhost:8080/dashboard](http://localhost:8080/dashboard)**. The development profile creates local FREE and PRO accounts and sample errors, and automatically authenticates loopback requests. These are demonstration records. Use the development profile only on your local machine.

| Service | Local address |
| --- | --- |
| Web dashboard | `http://localhost:8080/dashboard` |
| PostgreSQL | `localhost:5433`, database/user/password: `errly` |
| MongoDB | `mongodb://localhost:27017/errly` |
| RabbitMQ | `localhost:5672`, user/password: `errly` |
| RabbitMQ management | `http://localhost:15672`, user/password: `errly` |

Docker Compose starts dependencies only. To stop them while keeping stored data:

```bash
docker compose down
```

### Optional integrations

Local dashboard exploration and error ingestion do not require third-party credentials. External notifications, OAuth login, billing, and LLM analysis require their respective configuration.

| Integration | Configuration entry points |
| --- | --- |
| Email delivery | `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` |
| Google / GitHub login | `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` / `GH_CLIENT_ID`, `GH_CLIENT_SECRET` |
| Slack | `ERRLY_SLACK_ENABLED`, `SLACK_CLIENT_ID`, `SLACK_CLIENT_SECRET` |
| Discord | `ERRLY_DISCORD_ENABLED`, `ERRLY_DISCORD_CLIENT_ID`, `ERRLY_DISCORD_CLIENT_SECRET`, `ERRLY_DISCORD_BOT_TOKEN` |
| Telegram | `ERRLY_TELEGRAM_ENABLED`, `ERRLY_TELEGRAM_BOT_TOKEN`, `ERRLY_TELEGRAM_BOT_USERNAME` |
| LLM analysis | `ERRLY_LLM_ENABLED`, `OPENAI_API_KEY`, `ERRLY_LLM_MODEL` |
| Stripe billing | `ERRLY_STRIPE_ENABLED`, `ERRLY_STRIPE_SECRET_KEY`, `ERRLY_STRIPE_WEBHOOK_SECRET`, `ERRLY_STRIPE_PRO_PRICE_ID` |

See [backend configuration](errly-backend/src/main/resources/application.yml) for callback URLs, defaults, and additional options. SMTP defaults are placeholders; email delivery needs valid credentials.

## Integrate the SDK

1. Open `/projects/new` in the running dashboard and create a project. Save the API key shown after creation.
2. Build and install the SDK from this checkout:

   ```bash
   mvn -f errly-java/pom.xml clean install
   ```

3. Add the Spring Boot 3 module to the application you want to monitor:

   ```xml
   <dependency>
       <groupId>io.github.gms92</groupId>
       <artifactId>errly-spring-boot3</artifactId>
       <version>0.1.2</version>
   </dependency>
   ```

   For Spring Boot 2, use `errly-spring-boot2`. The version above matches the SDK POM in this checkout; local installation makes the example independent of package registry availability.

4. Configure the monitored application's `application.yml`:

   ```yaml
   errly:
     api-key: ${ERRLY_API_KEY}
     endpoint: http://localhost:8080/api/errors
     tracked-methods-enabled: false
     source-code-packages:
       - com.example
   ```

   Set `ERRLY_API_KEY` in that application's environment and replace `com.example` with your application's package. Keep its server on a different port from Errly, such as `8081`. If it runs inside a container, use an address that reaches the Errly host instead of container-local `localhost`.

5. Trigger an exception in a controller of the monitored application, then inspect the project's dashboard. New errors appear after the ingestion consumer processes the message.

HTTP body capture is disabled by default. Enable it selectively and configure `mask-fields` for sensitive fields. See [SDK configuration properties](errly-java/errly-spring/src/main/java/io/errly/ErrlyProperties.java) and the [SDK guide](errly-java/README.md).

## Tests

Run these commands from the repository root:

```bash
# Backend unit, controller, and integration tests.
# Integration tests start PostgreSQL and MongoDB through Testcontainers.
mvn -f errly-backend/pom.xml test

# SDK tests and installation of the current artifacts.
mvn -f errly-java/pom.xml clean install

# Capture scenarios against Spring Boot 2 and 3 fixtures.
mvn -f errly-test/pom.xml test -Derrly.java.version=0.1.2
```

Docker must be running for Testcontainers. The harness version override aligns it with the locally installed SDK: its POM currently defaults to `0.1.0`, while the SDK is `0.1.2`.

The [capture harness](errly-test/README.md) reports results by channel, fixture, and scenario. Its capture coverage measures the configured error scenarios, rather than source-code line coverage.

The [deployment workflow](.github/workflows/deploy-hetzner.yml) runs backend tests before building and deploying. The [SDK publishing workflow](.github/workflows/publish-errly-java.yml) defines the package release process.

## Repository guide

```text
errly-backend/    Spring Boot backend, dashboard, use cases, and persistence
errly-java/       SDK core, shared Spring integration, Boot 2 and Boot 3 modules
errly-test/       Capture harness and framework-specific test fixtures
deploy/hetzner/   Deployment configuration and log observability stack
docs/            Design specifications and implementation plans
```

For a code review, start with the [ingestion boundary](errly-backend/src/main/java/io/errly/backend/boundaries/ErrorIngestionBoundary.java), [broker publisher](errly-backend/src/main/java/io/errly/backend/application/ingestion/RabbitErrorIngestionPublisher.java), [ingestion use case](errly-backend/src/main/java/io/errly/backend/application/usecase/ingestion/IngestErrorUseCase.java), and [SDK transport](errly-java/errly-core/src/main/java/io/errly/ErrorSender.java).

## Documentation

- [Java SDK modules and release process](errly-java/README.md)
- [Capture verification harness](errly-test/README.md)
- [Hetzner deployment and log observability](deploy/hetzner/README.md)
- [Stripe configuration checklist](STRIPE_CONFIGURATION_CHECKLIST.md)
- [Design specifications](docs/superpowers/specs)

Specifications and plans describe design intent and may include work beyond the current implementation. Refer to code and configuration for current behavior.

## Maintainer and licensing

Maintained by [Guilherme Silva (@gms92)](https://github.com/gms92). Use [repository issues](https://github.com/gms92/errly/issues) for questions and bug reports if you have access.

The Java SDK POM declares Apache-2.0 licensing. This repository currently has no root-level license file; that SDK declaration should not be treated as a license grant for the entire backend and repository.
