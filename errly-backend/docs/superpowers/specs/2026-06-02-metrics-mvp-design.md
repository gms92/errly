# Metrics MVP Design

## Context

Errly already has an operational dashboard focused on investigating and acting on individual error groups. The MVP metrics page should not duplicate that workflow. It should provide an executive, historical overview of application health, while preserving the existing visual language of the product.

At the same time, email alerts will remain implemented in the backend but should be disabled in the frontend for now. Slack and Discord stay available in project settings.

The metrics experience also needs to respect the existing plan model. Free users are already naturally constrained by having a single project and no AI-driven error categorization. The metrics page should take advantage of those existing plan constraints instead of adding arbitrary new restrictions.

## Goals

- Add a new metrics page focused on historical health overview.
- Keep the UI consistent with the current Errly dashboard and settings screens.
- Make the default experience executive and simple for MVP.
- Support a Free project-level view and a Pro account-level view from the same page.
- Hide email alert controls in the frontend without removing backend support.

## Non-Goals

- Replacing the existing dashboard error investigation flow.
- Removing email alert logic, templates, ports, or backend use cases.
- Building a highly interactive analytics product with many filters.
- Adding a new notification channel as part of this MVP.

## Product Direction

The metrics page is a separate surface from the dashboard:

- `Dashboard`: operational workflow, active investigation, error actions, details.
- `Metrics`: executive historical overview, trend reading, and health summary.

Plan behavior:

- `Free`: metrics for the user's single project, with no category-based views.
- `Pro`: account-level metrics with project switcher, `All projects`, and multi-project summary blocks.

For Pro users, the default selection is `All projects`.

## UX Requirements

### Visual Language

The metrics page must preserve the existing Errly design system and feel native beside the current product:

- reuse the same dark theme, typography, spacing rhythm, borders, glow treatment, and card language already present in `dashboard.html`
- follow the same nav/header patterns used in the dashboard
- avoid a separate visual identity or drastically different layout system

### Information Architecture

The page should remain executive and simple for MVP. It should surface health signals, not deep investigation controls.

Top-level structure:

1. Header/navigation in the existing Errly pattern
2. Page title and scope controls
3. Executive summary cards
4. Main trend chart
5. Project-level health block when the plan supports multi-project views
6. Top error groups block

### Scope Controls

The page includes:

- time window emphasis on `7 days` and `30 days`

Plan-specific scope behavior:

- `Free`: no account-wide switcher; the page is scoped to the user's single project.
- `Pro`: project switcher with `All projects` and individual projects.

The page should always present both `7d` and `30d` summary values. The main chart should show the 30-day view by default.

### Summary Cards

The page should show these executive cards:

- `Errors · 7d`
- `Errors · 30d`
- `New error groups`
- `Returned errors`

Each card should include a comparison against the previous equivalent period.

Definitions:

- `New error group`: first occurrence of that group happened inside the selected period.
- `Returned error`: an error group previously resolved that reappeared during the selected period.
- `Previous equivalent period`: previous 7-day or 30-day window immediately before the current one.

### Main Trend Chart

The main chart should show:

- default metric: total error occurrences per day
- default range: 30 days

The user should be able to filter the chart by error category if desired, while keeping total occurrences as the default view.

For MVP, category filtering should be lightweight and optional, not the primary focus of the page.
Category filtering is a `Pro` capability only because Free does not have AI-driven categorization.

### Projects With Errors Block

When the scope is `All projects`, the page should show all projects that had at least one error during the selected period.

For each project row, show:

- project name
- total occurrences in the period
- most frequent error group in the period
- occurrence count of that most frequent error group
- most recent seen time for that top error group

This block exists to answer which specific error is dominating each project without pushing the user into the operational dashboard immediately.

This block is `Pro` only because it depends on multi-project account scope.

### Top Error Groups Block

Show the top 5 error groups for the current scope.

Each item should include:

- error group title
- occurrence count
- last seen timestamp
- category
- signal badges when applicable:
  - `New`
  - `Returned`

Ranking should be based primarily on occurrence count for MVP.

Plan behavior for this block:

- `Free`: show top groups for the user's single project without category filtering or category-based segmentation.
- `Pro`: show top groups for the current scope, including account-wide or per-project mode.

## Plan Gating

The metrics page should not be fully locked for Free users. The product strategy is to let Free users get useful historical value from their single project while reserving cross-project and category-driven analysis for Pro.

### Free

Free users should have access to:

- the metrics page
- `Errors · 7d`
- `Errors · 30d`
- `New error groups`
- `Returned errors`
- 30-day trend chart with total occurrences by day
- top error groups for their single project

Free users should not have:

- `All projects`
- project switcher
- `Projects with errors` multi-project block
- per-project cross-account comparison
- category filter or category-based charts

### Pro

Pro users should have access to:

- everything in Free
- `All projects`
- project switcher
- `Projects with errors` block
- most frequent error per project
- category filter on the trend chart
- multi-project account overview

## Backend Data Contract

The backend should provide a page-ready aggregated view model so the template can stay simple.

Suggested response shape:

- `scope`
  - selected project id or `all`
  - current time window context
  - active plan capabilities for conditional rendering
- `summary`
  - `totalErrors7d`
  - `totalErrors30d`
  - `totalErrors7dDelta`
  - `totalErrors30dDelta`
  - `newErrorGroups`
  - `newErrorGroupsDelta`
  - `returnedErrors`
  - `returnedErrorsDelta`
- `trend`
  - list of daily points for the last 30 days
  - each point contains:
    - `date`
    - `totalOccurrences`
    - optional per-category counts for Pro
- `topErrorGroups`
  - top 5 groups in current scope
- `projectsWithErrors`
  - only meaningful in `All projects` mode
  - all projects with at least one occurrence in period

## Calculation Rules

For MVP, calculations should stay explicit and deterministic:

- all counts are based on occurrences already stored by Errly
- `new` is determined by the first seen timestamp of the group
- `returned` is determined by the existing resolved-then-returned behavior already recognized by Errly
- deltas compare the current window with the immediately preceding equivalent window
- the top error per project is the group with the highest occurrence count during the selected period

If tie-breaking is needed, prefer:

1. higher occurrence count
2. more recent `lastSeen`
3. stable deterministic fallback such as id

## Frontend Scope Changes

### Metrics Page

Add a dedicated metrics page and route for authenticated users.

Expected behavior:

- `Free`: opens as the single-project metrics view
- `Pro`: opens as account-level metrics view and defaults to `All projects`
- `Pro`: allows switching to a single project
- preserves the current Errly styling and navigation conventions

### Project Settings

Email alert configuration should be hidden in the frontend for MVP:

- remove or hide the email alerts section from project settings UI
- keep Slack and Discord sections available
- do not remove backend email support
- do not remove existing domain fields or notification logic

This is a product-level disablement in the frontend, not a backend deletion.

## Testing Expectations

The implementation should include focused coverage for:

- metrics aggregation rules for 7-day and 30-day summaries
- delta calculations against previous windows
- plan-aware behavior for Free single-project scope vs Pro account scope
- project switch behavior for Pro account-wide vs Pro single-project scope
- project list block showing only projects with errors in the period for Pro account scope
- top error selection per project
- category filter availability only for Pro
- frontend settings behavior confirming email controls are hidden while Slack/Discord remain visible

## Risks

- If the metrics page becomes too detailed, it will duplicate the dashboard and weaken product clarity.
- If category handling is inconsistent, the chart filter will confuse more than help.
- If aggregation is done ad hoc in the template layer, future extension will become brittle.
- If visual consistency drifts from the dashboard, the page will feel bolted on.

## Recommendation

Implement the metrics MVP as an executive historical overview that answers:

- Is the application getting healthier or noisier?
- Which projects are contributing most to the problem, when the user is on Pro?
- What is the most frequent error in each affected project, when multi-project scope is available?
- Which error groups deserve attention first?

Keep the dashboard as the operational surface, and keep email support in the backend while hiding it in the frontend for this MVP.
