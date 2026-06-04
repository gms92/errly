# Telegram Alerts Design

## Objective

Add Telegram as a project alert channel using the same mental model already used for Slack and Discord:

- a user-level integration connection
- guided destination discovery
- per-project enablement and destination selection

Telegram should replace the practical role that email alerts used to cover for small users, while preserving Pro value through destination-type limits.

## Product Decision

Telegram availability will be plan-aware:

- `FREE`: Telegram alerts are allowed only for direct-message destinations
- `PRO`: Telegram alerts are allowed for direct messages, groups, and channels

Slack and Discord remain paid chat integrations as they are today.

This keeps Free useful after email-alert de-emphasis without fully collapsing the upgrade incentive for team-oriented chat delivery.

## Current State

The backend already has a clear notification pattern:

- project settings are updated through `UpdateAlertSettingsUseCase`
- alert delivery is orchestrated by `ProjectAlertNotifier`
- Slack uses a user-level workspace connection plus per-project channel selection
- Discord uses a user-level connection plus per-project guild and channel selection
- Slack and Discord sends are isolated so one failing channel does not block the others

The project settings page already exposes Slack and Discord connection state and per-project configuration.

## User Experience Goals

- Let a user connect Telegram once and reuse it across projects.
- Avoid manual entry of Telegram chat ids.
- Show only destinations the connected Telegram bot can actually send to.
- Keep the settings-page interaction visually and behaviorally close to Slack and Discord.
- Give Free users a simple Telegram path that works for personal alerts.
- Preserve Pro value by reserving group and channel delivery for paid accounts.

## Recommended Approach

Implement Telegram as a bot-backed integration owned by Errly.

The user connects Telegram at the account level, interacts with the bot, and then chooses from discovered Telegram destinations inside project settings. A destination becomes selectable only after the bot has already seen that conversation context.

This is preferred over free-text `chatId` entry because it:

- matches the guided setup model already used by Slack and Discord
- avoids invalid or stale pasted identifiers
- lets the backend enforce plan rules against a known destination type

## Architecture

### Domain and Persistence

Add a user-level Telegram connection entity and repository parallel in role to the existing Slack and Discord connection storage.

The connection should persist enough data to:

- link the Errly user to the Telegram integration state
- identify the Telegram user account that initiated the connection
- store any bot/session metadata needed to scope discovered destinations for that user
- support disconnect and reconnection cleanly later

Add Telegram-specific project fields:

- `telegramAlertsEnabled`
- `telegramChatId`
- `telegramChatTitle`
- `telegramChatType`

`telegramChatType` should explicitly distinguish `dm`, `group`, and `channel`.

Telegram fields must coexist with Slack and Discord fields. Updating Telegram settings must not overwrite Slack or Discord configuration.

### Integration Layer

Add a Telegram integration package parallel to the existing chat integrations, responsible for:

- building the Telegram connect/start flow
- recording or reconciling the user-level connection
- listing Telegram destinations visible to the connected user and bot
- classifying each destination as `dm`, `group`, or `channel`
- sending formatted alert messages to a selected Telegram destination
- disconnecting the Telegram connection

The Telegram client and destination-discovery logic should remain behind interfaces so application-layer tests do not depend on Telegram HTTP behavior.

### Application Layer

Add Telegram use cases mirroring the current integration pattern:

- connect or reconcile Telegram connection
- fetch Telegram connection summary
- list available Telegram destinations
- disconnect Telegram connection

Extend `UpdateAlertSettingsUseCase` so Telegram validation and persistence happen independently alongside Slack and Discord.

Extend `ProjectAlertNotifier` so Telegram sends are attempted when:

- Telegram alerts are enabled on the project
- a valid Telegram destination is configured
- the user has a valid Telegram connection
- the selected destination type is allowed for the user's plan

Telegram delivery must be isolated exactly like Slack and Discord delivery: failures log and stop at the Telegram branch only.

### Web and UI Layer

Add a Telegram card to project settings parallel to the Slack and Discord cards, containing:

- connection state
- connect or disconnect action
- enable or disable toggle
- destination selector
- plan-aware messaging when the current plan limits available destination types

The destination selector should show the destination title plus type so the user can distinguish:

- personal DM
- group
- channel

For Free users, the selector should only expose DM destinations. Group and channel options should not be selectable.

## User Flow

1. The user opens project settings.
2. The Telegram card shows whether Telegram is connected.
3. If not connected, the user starts the Telegram connection flow.
4. The user interacts with the Errly bot in Telegram.
5. The bot-backed integration records destinations the bot can message for that user.
6. The project settings page lists those destinations.
7. The user enables Telegram alerts and selects one destination.
8. Future project alerts are delivered to Telegram along with any other enabled channels.

If the user disconnects Telegram later, the Telegram destination selection becomes unavailable until reconnection. Slack and Discord settings remain untouched.

## Destination Discovery Model

Telegram does not naturally mirror Slack/Discord OAuth plus channel listing, so the discovery rule needs to be explicit.

A Telegram destination becomes eligible only after the bot has already been introduced to that destination:

- `DM`: the user sends a message to the bot
- `group`: the bot is added to a group and can observe that conversation
- `channel`: the bot is added with the permissions required for sending

Errly should store discovered destinations in a form that can be listed later without asking the user to paste identifiers manually.

The destination listing returned to the settings page should include:

- `chatId`
- `title`
- `type`

## Plan Rules

Telegram plan gating should be enforced on the backend, not only in the UI.

Rules:

- `FREE`
  - may enable Telegram alerts
  - may save only `dm` destinations
  - must be rejected if trying to save `group` or `channel`
- `PRO`
  - may save `dm`, `group`, or `channel`

This means the UI should filter options for clarity, but `UpdateAlertSettingsUseCase` remains the source of truth.

## Validation Rules

Backend validation should follow the same safety posture already used for Slack and Discord.

- If Telegram settings are submitted, the requesting user must own the project.
- If Telegram alerts are enabled, a Telegram destination must be selected unless the current UI flow intentionally allows persisting enablement before selection.
- The selected Telegram destination must exist in the set of destinations visible to the connected user.
- The stored `chatType` must match the discovered destination type.
- Free users must be rejected if the selected destination is not `dm`.
- Empty placeholder values from the UI must be normalized to `null`.

Invalid or stale destination ids should be rejected rather than silently persisted.

## Notification Delivery

Telegram should receive the same alert events currently sent to other channels:

- new error
- spike
- resolved-returned

The Telegram message format should stay aligned with Slack and Discord content:

- project name
- error title or summary
- key context already present in other notifications
- direct link back to Errly when available

Formatting can be adapted to Telegram message capabilities, but the content model should remain consistent across channels.

## Security and Operational Constraints

- Telegram bot credentials must come from application configuration.
- Sensitive bot credentials must never be rendered to the frontend.
- Disconnect should remove or invalidate the stored Telegram connection state for the user.
- Missing bot access, revoked permissions, or stale destinations must fail safely during list/send operations.
- Telegram failures must never block ingestion or the Slack/Discord branches.

## Testing

Add tests parallel to the current Slack and Discord coverage.

### Controller and Boundary Tests

- Telegram settings page model exposes connection summary
- destination listing endpoint returns discovered Telegram destinations
- disconnect endpoint removes stored Telegram connection
- settings page renders Telegram card and plan-aware destination behavior

### Application Tests

- alert settings save a Telegram DM destination for Free
- alert settings reject Telegram group or channel destinations for Free
- alert settings save Telegram DM, group, and channel destinations for Pro
- alert settings reject Telegram configuration when no user connection exists
- alert settings preserve Slack and Discord values when only Telegram changes

### Notification Tests

- Telegram notifications are sent for configured projects
- Telegram notifications are skipped when destination or connection is missing
- Telegram send failures do not block Slack or Discord sends

### Persistence and Integration Tests

- database migration creates Telegram connection storage and project fields
- project settings persist Telegram values end to end
- existing Slack and Discord behavior remains unchanged when Telegram is absent

## Database Changes

Add an additive migration for:

- Telegram user connection storage
- Telegram alert columns on `project`

The migration must preserve compatibility with existing project rows and existing Slack/Discord settings.

## Out of Scope

- manual chat-id entry
- multiple Telegram destinations per project
- redesigning Slack or Discord flows
- changing Slack or Discord entitlement rules
- redefining alert trigger semantics

## Risks and Decisions

- Telegram discovery is less standardized than Slack/Discord OAuth.
  - Decision: use an Errly-managed bot plus guided destination discovery.
- Free users may try to bypass plan limits with stale ids or crafted requests.
  - Decision: enforce `dm`-only rules in backend validation.
- Destination availability can change if the bot is removed from a group or channel.
  - Decision: keep send failures isolated and require reselection or reconnection when the saved target becomes stale.

## Success Criteria

- A user can connect Telegram once and reuse it across projects.
- A Free user can configure Telegram alerts to a personal DM destination.
- A Pro user can configure Telegram alerts to DM, group, or channel destinations.
- Project settings reject Telegram destinations that violate the current plan.
- Telegram send failures do not block ingestion or other notification channels.
- Existing Slack and Discord behavior remains intact.
