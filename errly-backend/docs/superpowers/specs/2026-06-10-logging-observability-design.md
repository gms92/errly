# Logging Observability Design

## Objective

Improve operational tracking in `errly-backend` by adding consistent, production-oriented logs across the most relevant flows without changing application behavior, business rules, or tests.

The goal is to make a single request or incident easy to follow from HTTP entry through business decisions, external integrations, and failure outcomes.

## Current State

The backend already contains useful logs in several boundaries, use cases, and integration clients, especially around ingestion and chat integrations.

The current gaps are:

- no request-wide correlation id across HTTP flows
- inconsistent event naming and field naming
- uneven coverage between boundaries, use cases, and external clients
- some logs identify users primarily by email instead of stable internal ids
- no consistent rule for what belongs at `INFO`, `WARN`, and `ERROR`

The result is that individual lines can be useful, but full-flow investigation remains harder than it should be.

## Product Decision

This change is strictly a logging and observability pass.

It will:

- add logs
- standardize log messages
- add request correlation through `MDC`

It will not:

- change domain behavior
- change API contracts
- add metrics or tracing infrastructure
- redesign logging storage or log shipping
- add or modify tests as part of this pass

## Recommended Approach

Adopt a production-oriented logging model based on structured message fields and request correlation.

The recommended shape is:

- `INFO` for important flow start/end points and business outcomes
- `WARN` for expected rejections, degraded behavior, and recoverable failures
- `ERROR` for failures that interrupt a use case or external interaction
- minimal additional `DEBUG`

Each relevant log line should prioritize semantic events over implementation details. The message should communicate what happened operationally, while fields provide stable filtering keys.

This is preferred over either:

- a minimal patch that fills only obvious gaps, because that would preserve inconsistency
- a debug-heavy approach, because that would create too much production noise

## Logging Model

### Message Style

Logs should use consistent semantic event names plus named operational fields.

Recommended pattern:

- `event=<semantic_event> key=value key=value`

Examples of field names:

- `requestId`
- `userId`
- `projectId`
- `provider`
- `path`
- `method`
- `status`
- `durationMs`
- `outcome`
- `reason`

This keeps logs queryable and understandable without making them dependent on implementation-specific class or method names.

### Class and Method Identification

Class and method names should not be manually repeated in every log message.

Instead:

- semantic event names remain the primary signal
- the logger name should remain available through the logging pattern
- manual `class` and `method` fields should be avoided except in rare, deeply technical cases where they add real operational value

This reduces noise and avoids coupling logs to refactor-sensitive implementation details.

### Levels

- `INFO`
  - request entry/exit
  - important business state transitions
  - successful completion of relevant external operations
- `WARN`
  - denied or rejected actions
  - degraded flows
  - recoverable external failures
  - skipped processing with meaningful operational consequences
- `ERROR`
  - failures that break the intended flow
  - exceptions from external calls or internal processing that abort the case

`DEBUG` should only be retained or added where it provides clear diagnostic value without becoming the primary tracking mechanism.

## Correlation Model

Add `MDC` correlation for HTTP requests.

### Required MDC Fields

- `requestId`
  - generated when absent
  - reused if a supported inbound request header is already present
- `userId`
  - populated when the request resolves an authenticated user
- `projectId`
  - populated when the flow resolves a concrete project context

### Request Lifecycle

A dedicated HTTP filter should:

- create or capture `requestId`
- place correlation fields into `MDC`
- log `request.started`
- measure duration
- log `request.completed`
- clear `MDC` in `finally`

The filter should avoid logging request bodies, response bodies, or sensitive headers.

### Async Propagation

Where the backend dispatches asynchronous work through `TaskExecutor`, the existing `MDC` context should be propagated at least for:

- `requestId`
- `userId` when already available
- `projectId` when already available

This prevents the request trail from breaking during asynchronous analysis or background follow-up triggered by a request.

## Scope

The logging pass should cover the operationally relevant flows in `errly-backend`.

### In Scope

- error ingestion
- tracked-method ingestion
- authentication and password-reset flows
- dashboard and detail flows only when meaningful context resolution or rejection occurs
- project creation and deletion
- alert settings updates
- Slack integration flows
- Discord integration flows
- Telegram integration flows
- alert dispatching across email, Slack, Discord, and Telegram
- Stripe checkout, portal, and webhook flows
- LLM-backed error analysis flows

### Out of Scope

- static pages
- trivial getters or simple read-only endpoints with no meaningful decision
- local-dev bootstrap and sample-data helpers
- repository-level logging for routine data access
- logging infrastructure changes outside the backend application itself

## Layer Responsibilities

To avoid duplication, each layer should log the details that only it knows best.

### HTTP Filter

Responsible for:

- request correlation
- request start log
- request completion log
- total request duration

### Boundaries and Controllers

Responsible for:

- externally visible flow entry
- request rejection visible at the HTTP boundary
- high-level completion of user-facing integration actions

Boundaries should not restate detailed business decisions that belong in use cases.

### Use Cases

Responsible for:

- business decisions
- state transitions
- eligibility checks
- skip reasons
- persistence outcomes when they matter operationally
- end-of-flow result

Use cases are the primary place for semantic event logs.

### Integration Clients

Responsible for:

- external call start
- external call completion
- external provider rejection or failure
- externally relevant target metadata such as provider, guild, channel, chat, or webhook type

Clients should not log sensitive payloads or secrets.

## Event Coverage by Flow

### Request-Level Events

Every relevant HTTP request should emit:

- `request.started`
- `request.completed`

Fields should include at least:

- `requestId`
- `method`
- `path`
- `status`
- `durationMs`

When available, also include:

- `userId`
- `projectId`

### Ingestion

Relevant events include:

- `ingest.request.accepted`
- `ingest.request.rejected`
- `ingest.request.rate_limited`
- `ingest.error.deduplicated`
- `ingest.error.created`
- `ingest.error.ignored`
- `ingest.error.resolved_returned`
- `ingest.analysis.started`
- `ingest.analysis.skipped`
- `ingest.analysis.completed`
- `ingest.analysis.failed`
- `ingest.body_pattern.analysis.started`
- `ingest.body_pattern.analysis.completed`
- `ingest.body_pattern.analysis.failed`

Important fields include:

- `projectId`
- `userId`
- `plan`
- `docId`
- `outcome`
- `reason`

### Authentication and Password Reset

Relevant events include:

- `auth.login.failed`
- `auth.register.completed`
- `auth.password_reset.requested`
- `auth.password_reset.completed`
- `auth.oauth.completed`

These logs should avoid email as the primary identity field. Use internal `userId` when resolved, and only use minimal external identity context when no stable internal id exists yet.

### Projects and Alert Settings

Relevant events include:

- `project.created`
- `project.deleted`
- `alert_settings.update.started`
- `alert_settings.update.completed`
- `alert_settings.update.rejected`
- `alert_settings.channel.resolved`

Important fields include:

- `projectId`
- `userId`
- `provider`
- `outcome`
- `reason`

### Slack, Discord, and Telegram Integrations

Relevant events include:

- `integration.connect.started`
- `integration.connect.redirect_prepared`
- `integration.oauth.callback.received`
- `integration.oauth.completed`
- `integration.summary.requested`
- `integration.destinations.listed`
- `integration.disconnect.completed`
- `integration.connection.synced`
- `integration.request.rejected`

Each log should include a `provider` field with values such as `slack`, `discord`, or `telegram`.

Provider-specific fields such as `guildId`, `channelId`, `teamId`, `telegramUserId`, or `chatId` may be included when operationally useful and not sensitive.

### Alert Dispatch

Relevant events include:

- `alert.dispatch.started`
- `alert.dispatch.skipped`
- `alert.dispatch.sent`
- `alert.dispatch.failed`

Important fields include:

- `projectId`
- `userId`
- `provider`
- `alertType`
- `destinationType`
- `outcome`
- `reason`

### Stripe Billing

Relevant events include:

- `billing.checkout.started`
- `billing.checkout.completed`
- `billing.portal.started`
- `billing.portal.completed`
- `billing.webhook.received`
- `billing.webhook.rejected`
- `billing.webhook.processed`
- `billing.webhook.failed`

These logs should include safe billing context such as event type, customer presence, subscription presence, and processing outcome, but never raw webhook payloads beyond what is already required for exception handling.

### LLM Analysis

Relevant events include:

- `llm.analysis.started`
- `llm.analysis.completed`
- `llm.analysis.failed`
- `llm.analysis.skipped`

Important fields include:

- `projectId`
- `userId`
- `docId`
- `provider`
- `model`
- `outcome`
- `reason`

Do not log prompts, full model responses, or sanitized customer error content just for observability.

## Security and Privacy Rules

The logging pass must follow a strict no-secrets, no-sensitive-payloads rule.

Never log:

- full API keys
- OAuth access tokens or refresh tokens
- bot tokens
- password-reset tokens
- session identifiers
- request bodies or response bodies
- stacktraces captured from customer applications as normal `INFO` context
- LLM prompts or full model outputs
- raw provider payloads unless already surfaced through exception handling and still safe

Prefer:

- internal ids
- booleans such as `codePresent=true`
- counts
- normalized reasons
- destination metadata that is already operationally necessary

User email may appear only where no internal user identity is available yet, and even then should not be the primary identifier once `userId` is known.

## Implementation Constraints

This pass must add logs only.

It must not:

- alter business decisions
- change flow control except where needed to attach logging and preserve existing behavior
- change endpoint contracts
- add feature logic
- introduce tests as part of this pass

Small supporting code for `MDC` population and propagation is allowed because it exists solely to enable logging correlation and should not change product behavior.

## Rollout Strategy

Apply the change incrementally inside the backend:

1. add request correlation filter and `request.started/request.completed`
2. standardize and fill gaps in boundaries for relevant user-facing actions
3. standardize use-case outcome logs for business decisions and state transitions
4. standardize integration client logs around external calls and failures
5. propagate `MDC` into asynchronous execution paths where request-triggered work continues

The rollout should preserve the useful existing logs and only replace messages when doing so improves consistency, queryability, or privacy posture.

## Risks and Mitigations

### Risk: Log Noise

Adding too many `INFO` logs can reduce signal quality.

Mitigation:

- log only meaningful transitions and outcomes
- avoid logging trivial reads
- keep most internal technical detail out of `INFO`

### Risk: Sensitive Data Exposure

Operational logs can easily expand into accidental payload capture.

Mitigation:

- use a strict field allowlist mindset
- prefer ids, counts, and reason codes
- never log customer payload content unless already intentionally handled as an exception case and still safe

### Risk: Broken Correlation in Async Work

Without explicit propagation, `MDC` context will be lost when work leaves the request thread.

Mitigation:

- propagate `MDC` into executor tasks used by request-triggered follow-up work

## Success Criteria

This design is successful when:

- a production request can be followed through backend logs by `requestId`
- the main backend flows have consistent event names and field names
- incidents involving integrations, alerts, billing, or LLM analysis can be reconstructed without reading ambiguous free-form messages
- logs expose less sensitive information than the current inconsistent mix
- behavior remains functionally unchanged apart from added observability

## Out of Scope Follow-Ups

Potential later work, but not part of this design:

- JSON log encoding
- distributed tracing
- metrics and dashboards derived from log events
- log shipping or retention policy changes
- extending the same logging model to `errly-java`
