# Client Input Error Analysis Card

## Goal

Adjust the AI analysis experience only for errors categorized as `Client Input Error`, without changing the current behavior for any other error category.

The current product treats every analyzed error as an engineering incident that benefits from an "investigation prompt". That framing works for backend bugs and infrastructure failures, but it is misleading for invalid input sent by the client. In this category, the useful question is not "how do I fix the bug in the application?" but "what likely input contract failed, and what should I check to reduce recurrence or improve the 4xx experience?"

## Scope

This change applies only when `analysisCategory == Client Input Error`.

Inside scope:

- Change the final AI analysis block shown in the dashboard/detail experience for `Client Input Error`
- Keep the AI explanation/summary for `Client Input Error`
- Replace the current investigation-prompt framing with a more appropriate guidance block
- Preserve current behavior for all other categories
- Update the same category-specific behavior anywhere the current prompt is rendered from the same analysis data

Outside scope:

- Reclassifying errors differently
- Reworking dashboard layout for all errors
- Depending on inbound request body capture from client SDKs
- Extracting exact invalid fields with deterministic parsing
- Changing AI analysis behavior for non-`Client Input Error` categories

## Product Decision

For `Client Input Error`, the product should continue to show AI-generated context, but the final card must stop presenting a "Use this prompt in your AI agent to investigate and fix the error" workflow.

Instead, that card should become a category-specific operational aid with two short sections:

- `Likely cause`
- `Next check`

This keeps the analysis useful while aligning the UX with the nature of the incident. These errors still matter on the dashboard, but they should be framed as contract/validation/client-behavior problems rather than internal defects by default.

## User Experience

### Unchanged for all other categories

For every category except `Client Input Error`, preserve the current behavior exactly:

- same AI explanation behavior
- same investigation prompt behavior
- same copy and rendering logic

### Changed for `Client Input Error`

For `Client Input Error`, preserve the current summary/explanation area and replace only the final prompt card.

New card intent:

- help the user understand the likely kind of invalid input
- suggest the next practical checks
- avoid implying that the right next action is "fix internal application bug"

Recommended structure:

- Card title: `Likely cause and next check`
- Section 1: `Likely cause`
- Section 2: `Next check`

Expected content characteristics:

- short and scannable
- technically grounded
- cautious when the evidence is weak
- focused on request contract, validation, expected format, endpoint behavior, and 4xx response clarity

The card should never pretend to know the exact invalid field unless the available evidence strongly supports that claim.

## Data and AI Behavior

The MVP must not depend on captured request body data from client applications, because that requires optional SDK configuration and would make the experience inconsistent across installations.

The AI content for `Client Input Error` should rely only on context already commonly available:

- `exceptionClass`
- `message`
- `stacktrace`
- `topClass`
- `topMethod`
- `topLine`
- request endpoint and HTTP method, when present

The system should still allow use of richer context if it already exists, but the feature must be useful without it.

### Output contract

For `Client Input Error`, the analysis path should produce content equivalent to:

- `analysisExplanation`: why this looks like invalid client input
- `clientInputLikelyCause`: short hypothesis about the failure mode
- `clientInputNextCheck`: short guidance about what to review next

For all other categories:

- keep using the existing explanation + investigation prompt flow

The implementation may either add dedicated fields for the new client-input sections or reuse existing storage with category-aware rendering, but it must satisfy this behavioral contract:

- `Client Input Error` must not render the current investigation prompt UI
- other categories must continue rendering exactly as they do now

## Prompting Strategy

When the guessed category is `Client Input Error`, the AI prompt should explicitly ask for:

- a brief explanation of why the error appears to be invalid client input
- one short `Likely cause`
- one short `Next check`

The instructions must also explicitly forbid overclaiming:

- do not invent exact invalid fields without evidence
- do not frame the issue primarily as an internal bug unless the provided context supports that
- prefer language like "likely", "appears", or "check" when certainty is limited

For all other categories, preserve the current prompting behavior.

## Rendering Rules

Category gate:

- If category is not `Client Input Error`, keep current rendering
- If category is `Client Input Error`, replace only the final prompt card

Fallback behavior for `Client Input Error`:

- If the new client-input-specific content is missing, show only the explanation and suppress the normal investigation prompt card
- Do not fall back to the old "use this prompt in your AI agent" UX for this category

This avoids mixed messaging and preserves the category-specific intent even when AI output is partial.

## Testing Strategy

Tests must prove both the new path and the preservation of existing behavior.

Required coverage:

- AI analysis generation for `Client Input Error` produces the new client-input-specific sections
- Rendering for `Client Input Error` shows the new card and does not show the old prompt copy
- Rendering for at least one non-client-input category still shows the current prompt copy unchanged
- Missing client-input-specific content does not re-enable the old prompt UI
- Existing categories continue passing their current controller/template tests

Priority is regression safety over feature breadth.

## Rollout Safety

This should be implemented as a narrow, category-gated behavior change.

Guardrails:

- no layout rewrite for the dashboard as a whole
- no shared behavior changes for other categories
- no dependency on optional SDK body-capture features
- no mandatory data migration

If implementation pressure creates ambiguity, preserve current behavior for non-`Client Input Error` categories and narrow the new behavior rather than broadening it.
