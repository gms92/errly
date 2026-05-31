# Free Plan Disabled Slack And Discord Toggles

## Goal

Prevent visual and interaction glitches on the Slack and Discord alert toggles in project settings for Free-plan users.

On the Free plan:

- the Slack and Discord toggles must render disabled by default
- users must see a clear upgrade message below each toggle
- the upgrade call to action must reuse the same classic upgrade UI used on the dashboard

## Scope

In scope:

- `Project settings` page only
- `Slack alerts` card
- `Discord alerts` card
- Free-plan rendering and interaction only

Out of scope:

- Changing Pro-plan behavior
- Changing billing flows
- Changing backend entitlement rules for Slack/Discord
- Adding new upgrade destinations or copy outside these cards

## Existing System

- Slack and Discord alerts are already paid-only features in project settings.
- Free users currently see upgrade copy inside each advanced section.
- The toggle itself still appears clickable, which creates a misleading state and visual glitch.

This means the fix should happen at render-time in the template, not as a new entitlement system.

## Desired Behavior

When `plan == FREE`:

- The Slack toggle is visible but disabled.
- The Discord toggle is visible but disabled.
- Clicking the disabled toggle does nothing.
- The advanced section should remain closed.
- A message appears below the toggle:
  - `Upgrade to Pro to enable Slack alerts`
  - `Upgrade to Pro to enable Discord alerts`
- Each message includes the same classic upgrade CTA style used on the dashboard.

When `plan != FREE`:

- Current behavior remains unchanged.

## Backend Design

No backend behavior change is required if the template already receives `plan`.

The controller should continue to expose `plan` exactly as it does today.

## Frontend Design

### Toggle behavior

- Render `disabled` on Slack and Discord toggle inputs when `plan.name() == 'FREE'`
- Keep the visual switch visible so the feature remains discoverable
- Ensure the locked state looks intentionally disabled, not broken

### Upgrade message

Render a compact upgrade block directly below the toggle row for Free users:

- Slack copy: `Upgrade to Pro to enable Slack alerts`
- Discord copy: `Upgrade to Pro to enable Discord alerts`

### CTA styling

Reuse the same dashboard upgrade CTA visual language:

- same core class or same CSS treatment
- avoid introducing a second competing upgrade button style

If the dashboard style is not reusable as-is, mirror it closely in the project settings template using the same naming or extracted shared rules.

## State Rules

For `FREE`:

- toggle disabled
- advanced section hidden
- upgrade message visible

For `PRO`:

- toggle enabled
- existing advanced section logic remains
- no locked-state upgrade message

## Testing

Add or extend project settings controller/template tests to verify:

- Slack toggle renders disabled on Free
- Discord toggle renders disabled on Free
- Slack upgrade message renders on Free
- Discord upgrade message renders on Free
- upgrade CTA uses the intended dashboard-style class or markup hook
- Pro plan does not render the disabled toggle state
- Pro plan does not render the locked-state message

## Risks

- If only JavaScript prevents interaction, the UI may still appear broken before scripts run.
- If a new ad hoc button style is introduced, upgrade CTAs will drift across the app.
- If the advanced section still becomes visible on Free, the page will feel inconsistent even with disabled toggles.

## Recommendation

Implement this as a template-only Free-state refinement:

- disable the Slack and Discord toggles at render time for Free
- show a clear upgrade message below each locked toggle
- reuse the dashboard upgrade CTA look so the upgrade path feels consistent
