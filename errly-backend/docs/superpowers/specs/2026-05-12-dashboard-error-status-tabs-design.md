# Dashboard Error Status Tabs Design

## Objective

Split the dashboard error area into three user-selectable sections on the same page:

- `Current errors`
- `Ignored errors`
- `Resolved errors`

Each section must display the count of distinct errors in that status directly beside the section title, and switching between sections must happen locally on the page without a reload.

## Current State

The dashboard currently renders a single `errors` list.

The backend already supports error-rule statuses through `ErrorRuleStatus`:

- `IGNORED`
- `RESOLVED`

However, the current dashboard use case suppresses any error whose signature matches an error rule, regardless of status. This means:

- current open errors are shown
- ignored errors are hidden
- resolved errors are hidden

The current UI also renders the ignore and resolve actions only for the single visible error list.

## User Experience Goals

- Keep all three error states accessible from the same dashboard page.
- Let users switch states instantly through buttons/tabs above the error list.
- Show the number of distinct errors for each status directly in the tab label.
- Preserve the existing error-card layout for all three states so the information stays consistent.
- Keep `Ignore` and `Mark as resolved` actions available only for current errors.

## Recommended Approach

Render three backend-prepared collections on the same page and toggle visibility in the browser.

Why this approach:

- It keeps business classification in the use case rather than the template.
- It avoids unnecessary request/response complexity for a simple tabbed view.
- It preserves fast switching between states.

Rejected alternatives:

- Classifying errors directly in Thymeleaf would push domain rules into the template.
- Loading each status through separate requests would add complexity with no user benefit for this scope.

## Data Design

The dashboard use case should stop returning a single undifferentiated error list and instead expose:

- `currentErrors`
- `ignoredErrors`
- `resolvedErrors`

Classification rule:

- Determine the error signature using the existing key: `exceptionClass + "|" + endpoint`
- If no rule matches the signature, the error belongs to `currentErrors`
- If a matching rule has status `IGNORED`, the error belongs to `ignoredErrors`
- If a matching rule has status `RESOLVED`, the error belongs to `resolvedErrors`

The tab counts come directly from the sizes of those three collections. These counts represent distinct error entries already returned by the dashboard query, not total hit volume.

## Rendering Design

Above the error cards, add a status-tab row with three buttons:

- `Current errors (N)`
- `Ignored errors (N)`
- `Resolved errors (N)`

Behavior:

- `Current errors` is the default active tab on page load
- Clicking a tab shows its panel and hides the other two panels
- No navigation or server round-trip is introduced for tab switching

Each panel renders the same existing error-card markup so users see the same information structure regardless of status.

## Empty States

Each tab needs its own empty state copy because "No errors yet" is only correct for the current list.

Proposed copy:

- Current: `No current errors`
- Ignored: `No ignored errors`
- Resolved: `No resolved errors`

The existing "create your first project" affordance should remain only when the user has no projects selected or available.

## Action Availability

Current errors:

- Show `Ignore`
- Show `Mark as resolved`

Ignored errors:

- Show no rule-action buttons

Resolved errors:

- Show no rule-action buttons

This keeps the behavior aligned with the user's request and avoids implying that historical state tabs support the same actions.

## Technical Design

### Backend

- Update `GetDashboardUseCase.Output` to expose three error collections instead of one
- Replace the current rule-filtering logic with status-based partitioning
- Keep tracked methods, subscriptions, and project selection behavior unchanged
- Update `DashboardController` to bind the three lists separately into the model

### Frontend Template

- Add the tab/button header above the error section
- Render one panel per status
- Extract or duplicate the current card loop as needed to keep the three panels structurally consistent
- Render counts beside each tab title from the corresponding list sizes
- Restrict rule-action controls to the current-errors panel

### Frontend Behavior

- Add small dashboard-local JavaScript for active-tab switching
- Use stable data attributes or ids so tab buttons target only their corresponding panels
- Default to the current-errors panel on initial render

## Testing

Add or update tests for:

- dashboard use case returns current errors when no rule matches
- dashboard use case returns ignored errors when rule status is `IGNORED`
- dashboard use case returns resolved errors when rule status is `RESOLVED`
- dashboard controller/template renders the three tab labels
- dashboard controller/template renders the correct counts beside each label
- dashboard controller/template shows only current-error actions in the current panel
- dashboard controller/template renders status-specific empty states

Browser-level interaction tests are optional here if the tab JavaScript remains minimal and the rendered structure is clearly testable from the server side.

## Out of Scope

- Reopening ignored or resolved errors from the dashboard
- Adding counters based on total hit count instead of distinct listed errors
- Changing ingestion behavior for ignored or resolved rules
- Changing tracked-method sections or other dashboard modules

## Risks and Decisions

- The error-card markup may become duplicated across three panels.
  - Decision: accept a small amount of duplication if it keeps the template change straightforward; only refactor if the duplication becomes hard to maintain during implementation.
- Empty-state wording could become misleading if there are no projects at all.
  - Decision: keep the project-creation affordance separate from status-empty copy.
- Future state transitions may require actions inside ignored or resolved tabs.
  - Decision: do not add them now; keep this change scoped to visibility and navigation.

## Success Criteria

- The dashboard shows three tabs for current, ignored, and resolved errors.
- Each tab label includes the number of distinct errors in that status.
- Switching tabs happens on the same page without reload.
- Current errors remain actionable with ignore and resolve buttons.
- Ignored and resolved errors become visible in their own tabs.
