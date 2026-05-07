# Discord Alerts Design

## Objective

Add Discord as a third notification channel for project error alerts, alongside email and Slack, using a user-level connection model and per-project server/channel selection that mirrors the current Slack experience.

## Current State

The backend already supports:

- email alerts configured directly on each project
- Slack alerts configured through:
  - a user-level workspace connection
  - Slack OAuth install/connect flow
  - channel discovery from the connected workspace
  - per-project channel selection and enable/disable state
  - asynchronous delivery during error alert dispatch

The project settings page already exposes separate sections for email and Slack and persists those settings through `UpdateAlertSettingsUseCase`.

## User Experience Goals

- Let a user connect Discord once at the account level.
- Let the user configure Discord alerts per project without affecting Slack or email.
- Let Slack and Discord be enabled at the same time for the same project.
- Avoid manual entry of server and channel names.
- Show only Discord servers and text channels that are valid for the connected user and installed bot.
- Keep the Discord setup flow close to the current Slack flow so the product feels consistent.

## Recommended Approach

Implement Discord using a user-level OAuth connection plus a bot-backed integration.

The user connects Discord from Errly, authorizes the app, and installs or authorizes the bot for a server. After the connection is established, the project settings page can list Discord servers available to that user and then list the text channels for the selected server. The project saves the chosen server and channel independently from Slack settings.

This approach is preferred over webhook-based configuration because it avoids manual secrets, reduces invalid configuration, and aligns with the existing Slack mental model already present in the application.

## Architecture

### Domain and Persistence

Add a new user-level Discord connection entity and repository equivalent in role to the existing Slack workspace connection.

The connection should persist enough information to:

- identify the Errly user who owns the connection
- identify the Discord user account
- store the tokens or credentials required for server and channel discovery
- store any metadata needed to refresh tokens or reconnect cleanly later

Project-level alert settings should be extended with Discord-specific fields:

- `discordAlertsEnabled`
- `discordGuildId`
- `discordGuildName`
- `discordChannelId`
- `discordChannelName`

These fields should coexist with the current Slack fields. Enabling or disabling one chat integration must not overwrite the other.

### Integration Layer

Add a new Discord integration package parallel to the Slack package, with responsibilities for:

- building the Discord connect/install URL
- handling the OAuth callback
- exchanging and storing tokens
- listing available guilds for the connected user
- listing eligible text channels for a selected guild
- sending formatted alert messages to a selected channel
- disconnecting the user-level Discord connection

The Discord HTTP client should stay isolated behind interfaces so the application layer can be tested without direct network calls.

### Application Layer

Add Discord-specific use cases matching the Slack flow:

- build connect URL
- handle OAuth callback
- fetch connection summary
- list guilds
- list channels for a guild
- disconnect connection

Extend project alert settings update logic so Discord validation and persistence happen alongside existing email and Slack validation.

Extend the error alert dispatch flow so Discord notifications are sent when:

- the project has Discord alerts enabled
- a valid guild and channel are configured
- the user has a valid Discord connection

Discord delivery should be asynchronous and isolated the same way Slack delivery is isolated today.

### Web and UI Layer

Add a Discord section to the project settings page parallel to the Slack section, containing:

- connection status
- connect/disconnect actions
- optional refresh action for server/channel data if needed by the implementation
- enable/disable toggle for Discord alerts
- server selector
- channel selector

The UI should load channels based on the selected server rather than asking the user to type names manually.

## User Flow

1. The user opens project settings.
2. The Discord section shows whether a Discord account is connected.
3. If not connected, the user clicks connect and completes the Discord authorization flow.
4. After connection, the user selects a Discord server from a list of available guilds.
5. The front end fetches text channels for that server.
6. The user enables Discord alerts and selects the target channel.
7. The user saves project settings.
8. Future project alerts can be delivered to email, Slack, Discord, or any combination of them.

If the user disconnects Discord later, the Discord UI becomes unavailable until reconnection. Email and Slack settings remain intact.

## Validation Rules

Backend validation should mirror the current Slack safety checks.

- If any Discord configuration is submitted, the requesting user must have a Discord connection.
- If `discordAlertsEnabled` is `true`, both `discordGuildId` and `discordChannelId` must be present.
- The selected guild must belong to the connected user context returned by Discord.
- The selected channel must belong to the selected guild.
- Channel selection must be limited to channel types valid for notifications.
- Empty placeholder values from the UI must be normalized to `null`.

The backend should reject invalid or stale combinations rather than silently saving mismatched guild/channel data.

## Notification Delivery

Discord alerts should follow the same event trigger as Slack alerts: new error alerts for projects that have chat notifications enabled.

The Discord message format should be close to the Slack message structure so users receive the same information across channels:

- project name
- error title or summary
- environment or source context when available
- occurrence metadata already surfaced in existing notifications
- direct link back to Errly when applicable

Formatting can be adapted to Discord message capabilities, but the content model should stay aligned with Slack and email.

Failures during Discord delivery must not block:

- error ingestion
- database persistence
- email delivery
- Slack delivery

Delivery failures should be logged with enough context to diagnose permissions, missing channels, revoked tokens, or API failures.

## Security and Operational Constraints

- Discord secrets and tokens must come from application configuration, not hardcoded values.
- Sensitive credentials must never be rendered back to the front end.
- The disconnect flow should remove persisted Discord credentials for the user.
- The application should tolerate revoked tokens or removed bot access by surfacing the connection as invalid and failing safely during send/list operations.

## Testing

Add tests parallel to the current Slack coverage.

### Controller and Boundary Tests

- connect endpoint redirects to Discord install URL
- callback endpoint handles success and validation failures
- connection summary endpoint returns connected state
- guild listing endpoint returns available servers
- channel listing endpoint returns channels for a selected guild
- disconnect endpoint removes the stored connection

### Application Tests

- alert settings can save Discord fields when the user has a valid connection
- alert settings reject Discord enablement without a selected channel
- alert settings reject Discord configuration when no user connection exists
- alert settings reject guild/channel mismatches

### Integration-Service Tests

- Discord message payload includes the expected alert sections
- channel delivery uses the configured guild/channel context correctly
- Discord client errors are surfaced and handled without crashing the caller

### Persistence and Integration Tests

- database migration creates the Discord connection storage and project fields correctly
- project settings persist Discord values end to end
- existing email and Slack behavior remains unchanged when Discord fields are absent

## Database Changes

Add a migration for:

- a Discord user connection table
- new Discord configuration columns on `project`

The migration must be additive and compatible with existing project rows and Slack/email settings.

## Out of Scope

- Discord direct-message notifications
- configuring Discord through manual webhook URLs
- sharing one Discord connection across multiple Errly users
- replacing or redesigning the existing Slack flow
- changing the trigger semantics for email or Slack alerts

## Risks and Decisions

- Discord permissions are more failure-prone than manual email configuration.
  - Decision: rely on guided guild/channel discovery instead of free-text entry.
- User access may change after configuration if the bot is removed or permissions are revoked.
  - Decision: keep send failures isolated and require reconnection or reselection when data becomes stale.
- Slack and Discord settings now evolve independently on the same project.
  - Decision: validate and persist each integration explicitly so one does not overwrite the other.

## Success Criteria

- A user can connect Discord once and reuse that connection across projects.
- A project can enable Discord alerts with guided server and channel selection.
- A project can use email, Slack, and Discord simultaneously.
- Saving project settings rejects invalid Discord configurations.
- Sending a Discord alert does not block ingestion or other channels when Discord fails.
- Existing email and Slack behavior remains intact.
