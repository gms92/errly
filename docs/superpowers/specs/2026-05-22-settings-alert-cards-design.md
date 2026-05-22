# Settings Alert Cards Simplification

## Objective

Simplify the `Email`, `Slack`, and `Discord` alert cards on the project settings page so the alert enablement flow feels consistent and independent.

The main user-facing goals are:

- move the `Slack` and `Discord` toggles to the beginning of the card, matching `Email`
- keep `Slack` and `Discord` collapsed when disabled
- only reveal connection status, actions, and channel controls after the toggle is enabled
- remove the misleading dropdown arrow shown on the Slack channel text input
- replace generic browser alerts for Slack/Discord failures with project-styled inline feedback

## Current Problems

### Slack and Discord cards are visually heavier than Email

`Slack` and `Discord` currently show plan, status, connection actions, and channel controls before the user has opted into alerts. This makes the cards feel denser than `Email` and weakens the enablement flow.

### Slack input inherits select styling

The Slack channel field is a text input but shares the `.slack-select` styling used by real `<select>` controls. That shared styling causes a select-like affordance, including the dropdown arrow treatment, even though the Slack field is typed text with datalist assistance.

### Error handling is generic

Slack and Discord save/connect failures still rely on `alert(...)` in several paths. That breaks the visual language of the page and produces abrupt, low-context feedback.

## Chosen Approach

Use a progressive disclosure pattern inside the existing cards.

Each card keeps the current title and icon header. Inside the card:

- the first visible row is the toggle row
- when the toggle is off, the advanced section stays hidden
- when the toggle is on, the card expands to reveal the integration-specific content

This keeps the current single-page layout and avoids splitting settings into separate screens or introducing a wizard.

## Card Behavior

### Email

`Email` keeps its current structure. It remains the visual reference for the other cards.

### Slack

When disabled:

- show only the toggle row and descriptive text
- hide workspace status
- hide current channel status
- hide connect/disconnect/refresh actions
- hide channel input and validation help
- hide save-related error box

When enabled:

- reveal the workspace status and current Slack channel status
- reveal connect/disconnect/refresh actions
- reveal the channel text input backed by datalist suggestions
- reveal save button and any inline error feedback tied to Slack

### Discord

When disabled:

- show only the toggle row and descriptive text
- hide account/server/channel status
- hide connect/disconnect/refresh actions
- hide guild/channel selects
- hide bot access prompt area
- hide save-related error box

When enabled:

- reveal connection status and current server/channel status
- reveal connect/disconnect/refresh actions
- reveal server and channel selectors
- reveal bot access guidance area when relevant
- reveal save button and any inline error feedback tied to Discord

## UI Structure Changes

### Expandable content region

Introduce a dedicated expandable container for `Slack` and another for `Discord`. The existing JavaScript toggle handlers should control both:

- channel field visibility
- full advanced section visibility

The advanced section should use the same show/hide pattern already used elsewhere in the page: CSS class plus `hidden` attribute for predictable rendering.

### Slack input styling split

Separate the shared control styling into:

- a base control class used by both input and select
- a select-specific class that adds the native dropdown arrow treatment only to `<select>`

The Slack text input should keep the same dimensions, typography, border, and background as the selects, but without the select arrow affordance.

## Error Feedback Design

Replace generic `alert(...)` usage in Slack and Discord save/connect flows with inline feedback blocks styled like the rest of the page.

Requirements:

- use a card-local error box near the relevant controls
- keep the current field-level error text for channel/guild validation where useful
- add a stronger section-level error surface for integration failures such as:
  - Slack channel not found
  - Slack workspace disconnect failure
  - Discord account disconnect failure
  - Discord bot authorization/channel access failure
- preserve contextual messages already returned by the backend

Visual direction:

- reuse the project palette
- dark surface with red border/accent
- compact text, same typography family as the page
- no browser-native modal alerts

## JavaScript Changes

The page script should be adjusted to:

- control advanced section visibility for Slack and Discord from the main toggle
- route Slack/Discord failures into integration-specific inline feedback instead of `alert(...)`
- clear stale error feedback when the user retries, toggles off, or selects a valid value
- keep existing save independence behavior intact

## Testing Strategy

Add or update controller/view assertions to cover:

- Slack advanced section container present and intended for toggle-driven visibility
- Discord advanced section container present and intended for toggle-driven visibility
- removal of browser `alert(...)` usage for Slack and Discord save validation paths in the rendered page script
- Slack input rendered with dedicated text-input styling hook instead of select-only affordance

Use targeted UI-rendering assertions rather than full browser automation.

## Non-Goals

- no backend contract changes
- no redesign of plan gating logic
- no switch from datalist to custom combobox for Slack in this change
- no multi-step modal or separate settings page
