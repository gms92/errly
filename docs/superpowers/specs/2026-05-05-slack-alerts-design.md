# Slack Alerts Design

## Objective

Add Slack as a second alert channel for Errly projects. Email remains available for all plans. Slack is available only for paid plans (`PRO` and `BUSINESS`).

The first version should let a user:

- Connect one Slack workspace to their Errly account.
- Choose one Slack channel per project.
- Receive the same project alerts already supported by email in that selected channel.

The first version should not support:

- Multiple workspaces per user.
- Multiple channels per project.
- Per-alert-type Slack routing.
- Slack notifications for subscription quota warnings and quota limit emails.

## Product Rules

- `FREE` users can only configure and receive email alerts.
- `PRO` and `BUSINESS` users can configure email alerts and Slack alerts.
- Slack configuration must be enforced in backend rules, not only hidden in the UI.
- Existing email alert behavior must remain unchanged and independent from Slack delivery.
- If Slack delivery fails for a project alert, email delivery should still proceed normally when email is enabled.

## Integration Model

Use Slack OAuth with an Errly bot installation.

Why this model:

- The user requirement is to choose organization and channel inside Errly.
- Posting by channel requires workspace authorization and a valid channel identifier.
- OAuth allows Errly to verify the workspace, store installation credentials, and later list or validate channels.

Initial installation scope:

- One Slack workspace connected per Errly user.
- One bot installation record per user.
- One selected Slack channel per project.

## Data Model

### New user-level Slack connection entity

Add a persistent entity for the Slack installation owned by an Errly user. Suggested fields:

- `id`
- `user_id`
- `slack_team_id`
- `slack_team_name`
- `bot_access_token` or encrypted token field
- `bot_user_id`
- `installed_at`
- `updated_at`

Constraints:

- `user_id` unique for the initial version, because only one workspace per user is supported.
- `slack_team_id` unique to prevent duplicate rows for the same workspace.

Security:

- Slack bot tokens must not be exposed back to the browser.
- Store the token encrypted at rest if the project already has a pattern for secrets; otherwise isolate the field behind a dedicated persistence boundary so encryption can be introduced without changing callers.

### New project-level Slack alert fields

Extend `Project` with Slack alert configuration:

- `slackAlertsEnabled`
- `slackChannelId`
- `slackChannelName`

Notes:

- `slackChannelId` is the durable identifier used for delivery.
- `slackChannelName` is cached display data for the UI and can be refreshed later if the channel is renamed.
- The project should not store a workspace token directly; it should reference the user-owned installation through the existing project owner relation.

## Backend Flow

### 1. Slack connect flow

Add endpoints/use cases for:

- Starting Slack OAuth install.
- Handling the OAuth callback.
- Saving or replacing the user Slack installation.
- Disconnecting the Slack workspace.
- Returning the current connected workspace summary for the settings page.

Expected behavior:

- Only authenticated users can connect or disconnect Slack.
- When a user reconnects Slack, Errly updates the stored installation record.
- If Slack OAuth fails, no partial project configuration should be saved.

### 2. Channel selection flow

Add an authenticated endpoint that returns available Slack channels for the connected workspace.

Initial behavior:

- Return public channels first.
- If the chosen scope and bot permissions already make private channels visible, they may be included too.
- If private channels require more complexity in the first cut, public channels only is acceptable as long as the UI states that clearly.

Recommended delivery detail:

- Persist `channelId` and `channelName` after selection.
- Validate that the selected channel belongs to the user-connected workspace before saving it to the project.

### 3. Project alert settings update

Extend `PATCH /projects/{id}/alerts` and `UpdateAlertSettingsUseCase.Input` to accept Slack fields:

- `slackAlertsEnabled`
- `slackChannelId`
- optional `slackChannelName`

Validation rules:

- `FREE` plan: reject any attempt to enable Slack alerts or save a Slack channel.
- `PRO/BUSINESS`: allow Slack only if the user has a connected workspace.
- If `slackAlertsEnabled=true`, `slackChannelId` is required.
- If Slack is disabled, the project may keep the last selected channel for convenience, but delivery must not occur until re-enabled.
- Only the project owner can update Slack settings, same as current email settings.

Recommended failure response:

- Use a validation-style `400` for malformed Slack configuration.
- Use `403` or an equivalent explicit business-rule error for plan gating if the current controller pattern can support it cleanly.
- Keep the existing “project not found or not owned” behavior opaque.

### 4. Alert sending

Introduce a generic project-alert notifier abstraction instead of expanding `EmailNotificationPort` into a mixed transport interface.

Recommended shape:

- Keep `EmailNotificationPort` focused on email transport.
- Add a `SlackNotificationPort`.
- Add a small orchestration service/use case layer that fans out project alerts to enabled channels.

For the initial scope, this orchestrator should handle:

- New error alert
- Spike alert
- Resolved-returned alert
- Tracked-method anomaly alert

Delivery rules:

- Email checks continue to use the current email flags and recipient list.
- Slack checks use `slackAlertsEnabled`, project paid-plan eligibility, existing user installation, and selected channel.
- A Slack send failure should be logged with project and channel context and should not suppress email delivery.

### 5. Slack message format

Initial messages can be plain and compact. They do not need Block Kit in the first version.

Each message should include:

- Alert type
- Project name
- Error or tracked-method title
- Timestamp or occurrence context when available
- Deep link back to Errly (`/errors/{id}` or `/tracked-methods/{id}`)

This keeps the first version cheap to ship while preserving room for richer formatting later.

## UI Changes

Update the project settings page to add a new Slack section next to the existing email configuration.

Minimum UI states:

- No Slack connected:
  - Show connected status as absent.
  - Show a “Connect Slack” action.
  - If the user is `FREE`, show Slack as a paid-only feature and route to upgrade instead of allowing setup.

- Slack connected:
  - Show workspace name.
  - Show a channel selector.
  - Show a toggle to enable Slack alerts for the project.
  - Allow disconnecting the workspace.

- `FREE` plan:
  - Email settings remain usable.
  - Slack controls are disabled or replaced by an upgrade CTA.

- `PRO/BUSINESS` without a selected channel:
  - Slack enable toggle should not persist `true` without a valid channel choice.

The existing settings page already saves alert settings through a JSON `PATCH`. Reuse that shape and extend it rather than creating a second project-settings save path.

## Error Handling

- Missing Slack installation during project save: reject Slack enablement.
- Missing or invalid channel at send time: log and skip Slack for that alert.
- Revoked bot token: mark delivery as failed in logs, keep email independent, and surface reconnect guidance in the UI on next settings load if practical.
- Channel renamed after selection: continue using `channelId`; refresh `channelName` opportunistically when the channel list is fetched again.

## Testing Strategy

### Unit tests

Add or update tests for:

- Slack plan gating in project alert settings.
- Saving Slack configuration only for `PRO/BUSINESS`.
- Rejecting Slack enablement without connected workspace.
- Rejecting Slack enablement without channel.
- Fan-out behavior where email and Slack are evaluated independently.
- Slack failure not preventing email delivery.

### Controller tests

Add boundary tests for:

- `PATCH /projects/{id}/alerts` with paid vs free plans.
- Slack connect/callback/disconnect endpoints.
- Channel list endpoint requiring authentication and existing installation.

### Integration tests

Use mocked notification ports for backend integration tests, consistent with the existing `EmailNotificationPort` mocking pattern.

Integration coverage should verify:

- Paid user can save Slack project settings.
- Free user cannot save Slack project settings.
- Existing email behavior remains unchanged when Slack fields are absent.

## Implementation Notes

- Preserve the current project-level email alert model; Slack is additive.
- Avoid coupling Slack transport details into the email service implementation.
- Prefer a small, explicit persistence model for Slack installation data instead of overloading `Project`.
- Build the first cut around one workspace per user and one channel per project; future multi-workspace support can be added by relaxing the user-level uniqueness and adding workspace selection in the UI.

## Rollout Sequence

1. Add persistence model and migrations for Slack installation and project Slack fields.
2. Add Slack OAuth connect/callback/disconnect flow.
3. Add channel-list endpoint and backend validation.
4. Extend project alert settings API and UI.
5. Add Slack notification port and project-alert fan-out orchestration.
6. Rewire existing alert use cases to call the orchestrator.
7. Add tests covering gating, save flow, and delivery fan-out.
