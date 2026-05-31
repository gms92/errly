# Free Email Usage In Project Settings

## Goal

Show Free-plan monthly email alert usage inside the `Email Alerts` card on the project settings page.

The UI should make it explicit that this is a Free-plan limitation and show the current monthly usage in the format:

`Free plan: X / 20 emails used this month`

## Scope

In scope:

- Project settings page only
- `Email Alerts` card only
- Free plan only
- Monthly count already tracked by the subscription model

Out of scope:

- Changing plan limits
- Changing email sending behavior
- Adding a progress bar
- Adding the same usage display to account settings, dashboard, or upgrade page

## Existing System

- Email alert eligibility already uses the subscription and plan limits.
- Free-plan email alert counts are already tracked on the subscription for the current billing period.
- Project settings already renders plan-aware UI for email/slack/discord sections.

This means the change should reuse the current subscription state instead of creating a separate counter.

## Desired Behavior

When the current user is on `FREE`:

- The `Email Alerts` card shows a Free-plan usage line.
- The line reads `Free plan: X / 20 emails used this month`.
- The line is visually noticeable and clearly framed as a Free-plan limit.
- If usage is near the limit, the line uses stronger emphasis.
- If usage reaches the limit, the line uses limit-reached styling.

When the current user is not on `FREE`:

- The usage line is not shown.

## Data Source

The displayed values come from the current authenticated user's subscription:

- Plan: `subscription.plan`
- Current monthly email usage: `subscription.emailAlertCountCurrentPeriod`
- Monthly limit for Free: existing plan-limit constant for email alerts

The page must not calculate usage from project-level settings or historical email records.

## Backend Design

The controller that renders project settings should ensure the template has access to:

- The current subscription
- The Free-plan monthly email limit

Preferred approach:

- Reuse an already loaded `subscription` model attribute if present
- Add a dedicated model attribute for the email limit if the template does not already have one

No persistence or domain behavior changes are needed.

## Frontend Design

Location:

- Inside the existing `Email Alerts` card in project settings
- Near the email alert controls, where the limit is visible before or alongside save actions

Content:

- `Free plan: X / 20 emails used this month`

Visual treatment:

- Normal state: informational but clearly visible
- Near limit: stronger emphasis
- At limit: warning/error emphasis

Implementation style:

- Follow the existing visual language of the settings page
- Do not introduce a new component system
- Keep the markup simple and conditional on `FREE`

## State Rules

Suggested threshold behavior:

- Normal: usage below 80% of limit
- Near limit: usage from 80% to 95% of limit
- Limit reached: usage at or above limit

These thresholds are presentation-only and do not change sending logic.

## Testing

Add controller/template coverage for project settings rendering:

- Free plan renders the usage line
- Rendered text includes the current count and limit
- Pro plan does not render the usage line
- Near-limit and limit-reached states render the expected CSS hooks or text markers

If project settings tests already cover subscription-aware rendering, extend them instead of creating duplicate coverage.

## Risks

- Using a project-specific metric instead of the subscription-wide monthly counter would mislead users.
- Hardcoding `20` in multiple places would drift from domain limits over time.
- Rendering the message for Pro users would create incorrect expectations.

## Recommendation

Implement this as a small controller + template enhancement:

- expose the existing subscription usage and Free email limit to the template
- render a Free-plan-only usage notice in the `Email Alerts` card
- style it with escalating emphasis as usage approaches the monthly limit
