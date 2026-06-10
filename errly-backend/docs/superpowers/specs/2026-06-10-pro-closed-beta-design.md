# Pro Closed Beta And Cancellation Design

## Context

Errly now has a working Free/Pro subscription model, Stripe checkout entrypoint, Stripe webhook synchronization, upgrade UI, and Stripe customer portal entrypoint. The next rollout step is not a broad Pro launch. It is a controlled paid beta with limited operational risk.

The product goal is to admit only a small number of paying Pro users first, observe real usage, support load, and product stability, then remove the cap later. At the same time, Free must remain available so acquisition and onboarding continue during the beta.

This rollout also cannot rely on manual cancellation by email. Before launching a paid recurring Pro plan, Errly needs a clear self-serve cancellation path in the authenticated product.

## Goal

Launch Pro as a temporary closed beta with:

- at most 20 active Pro subscriptions at a time
- Free signup and Free usage still open
- a logged-in waitlist flow when the Pro beta is full
- self-serve Pro cancellation before production rollout

## Non-Goals

- Public waitlist on the landing page
- Automated outreach when the beta reopens
- Admin tooling for manually curating waitlist entries
- Immediate cancellation with prorated refund logic
- Complex beta cohort segmentation or invite-only admission
- Multi-plan pricing redesign

## Product Rules

### Closed Beta Capacity

- The Pro beta capacity is `20 active Pro subscriptions at a time`.
- Capacity is dynamic, not historical.
- If an active Pro subscription ends or is canceled and its paid access period finishes, a slot becomes available again.
- The cap applies only to new Pro activations.
- Existing active Pro users keep their plan and billing access.

### Free Remains Open

- New user registration remains open.
- Users can continue using the Free plan normally.
- The beta cap must not block Free onboarding, login, project creation, or existing Free plan workflows.

### Waitlist Scope

- The waitlist is only shown to authenticated users.
- The waitlist is only needed when the Pro beta is full.
- The waitlist stores only email.
- The authenticated user's email is the source of truth for the first version.
- Duplicate waitlist entries must be prevented.

### Cancellation Requirement

- Self-serve Pro cancellation is required before launching paid Pro broadly.
- The first version should support cancellation at the end of the billing period.
- Immediate cancellation is out of scope for this rollout.
- When a user schedules cancellation, they remain on Pro until the paid billing period ends.

## Current System Constraints

The existing backend already provides the right extension points:

- `CreateStripeCheckoutSessionUseCase` is the backend gate before Stripe checkout starts.
- `UpgradeController` and `upgrade.html` already render plan-aware upgrade UI.
- `CreateStripeCustomerPortalSessionUseCase` and `/account/billing` already exist for Stripe self-service billing entry.
- Subscription state is already synchronized through Stripe webhook handling.

This means the rollout should enforce the beta limit in backend logic, then reflect that state in the UI. The UI must not be the only barrier.

## Data Model

### Pro Beta Availability

The beta capacity should be derived from current subscription data, not stored as a mutable counter.

Required query capability:

- count subscriptions that currently occupy a Pro beta slot

For the first version, a slot should count only subscriptions that are effectively active for Pro access. At minimum this includes:

- `plan = PRO`
- status representing an active paid subscription

If the Stripe synchronization model supports scheduled cancellation while the subscription still has paid access, those subscriptions still count toward the 20-slot cap until the paid period actually ends.

### Waitlist Table

Add a dedicated waitlist entity/table, separate from `Subscription`.

Suggested fields:

- `id`
- `user_id`
- `email`
- `created_at`
- `notified_at` nullable for future reopen-email workflows

Constraints:

- unique by `user_id`
- unique by normalized `email`

The waitlist represents interest in future Pro access. It must not be overloaded into the subscription table because it is not a subscription state.

## Backend Design

### Pro Beta Status Service

Add a small use case or service to centralize beta availability.

Suggested responsibilities:

- count active Pro subscriptions
- expose the configured capacity
- answer whether the beta is open or full
- expose remaining slots if helpful for UI

Suggested output shape:

- `capacity`
- `activeCount`
- `full`
- `remainingSlots`

This logic should be reused by both upgrade page rendering and checkout enforcement.

### Checkout Enforcement

`CreateStripeCheckoutSessionUseCase` must enforce the beta cap before creating a Stripe checkout session.

Behavior:

- if the requesting user already has active Pro, preserve current existing guards
- if the requesting user is Free and the beta still has capacity, continue normally
- if the requesting user is Free and the beta is full, reject checkout before talking to Stripe

This rejection should use a specific domain error instead of a generic `IllegalStateException`, so controllers and tests can distinguish:

- already subscribed
- Stripe unavailable
- Pro beta full

### Waitlist Enrollment

Add a dedicated use case for joining the Pro waitlist.

Responsibilities:

- resolve the authenticated user
- persist the user's current email
- avoid duplicate entries
- return a result suitable for success/already-joined UI messaging

No email sending is required in this version.

### Subscription Cancellation

Errly should use the existing Stripe customer portal as the first version of self-serve cancellation rather than building custom cancellation primitives in the app.

Required behavior:

- authenticated Pro users can enter Stripe customer portal from the product
- the Stripe portal must allow subscription cancellation
- cancellation mode is `cancel at period end`
- if Stripe reports a scheduled cancellation, Errly must reflect that state in product messaging
- when the subscription actually ends, webhook processing must downgrade access and free the beta slot

The backend remains source-of-truth from Stripe webhook state, not from optimistic frontend assumptions.

## Frontend Design

### Upgrade Page

The upgrade page has two states for Free users.

When Pro beta has capacity:

- keep the existing upgrade CTA to Stripe checkout
- optionally add light messaging that Pro is in a temporary closed beta

When Pro beta is full:

- remove or disable the purchase CTA for new Pro upgrades
- show short messaging that Pro is temporarily in a closed beta for testing
- make it explicit that the beta should not last long
- show a simple authenticated waitlist form using the current user's email
- show a success state when the user joins the waitlist
- show an already-joined state if applicable

Users who already have Pro should continue seeing billing management entrypoints instead of waitlist messaging.

### Billing / Account Messaging

For Pro users with scheduled cancellation:

- show clear account messaging that the subscription will end on the billing period end date
- make it visible in authenticated billing/account surfaces
- keep the tone factual and explicit about continued access until that date

Suggested message pattern:

- `Your Pro plan will end on <date>.`

If Stripe portal and current integration support undoing a scheduled cancellation before period end, Errly should preserve that capability through the portal rather than building a separate in-app resume flow in this version.

## Cancellation Best Practices Adopted

This rollout should explicitly follow the safer SaaS pattern for recurring subscriptions:

- self-serve cancellation in the authenticated product
- no forced email or human-intervention cancellation path
- cancellation available through the same online surface category as signup
- clear explanation of effective end date
- confirmation after cancellation
- optional cancellation reason only if provided by Stripe, never as a blocker
- subscription state driven by Stripe events

For Errly v1, the Stripe-hosted customer portal is the right implementation because it is simpler, faster, and more reliable than building a custom cancellation flow before the product has operational history.

## UX Copy Direction

The closed beta messaging should frame the limitation as intentional product testing, not system failure.

Recommended themes:

- Pro is temporarily in closed beta
- only a limited number of active paid accounts are being monitored closely
- new spots should reopen after the test period

The wording should avoid:

- implying a guaranteed reopen date if one is not operationally certain
- implying the waitlist automatically grants access
- implying technical outage or broken checkout

## Testing

Required coverage:

- beta status service returns correct counts and full/open state
- checkout is allowed when active Pro count is below 20
- checkout is blocked when active Pro count is 20
- subscriptions scheduled to end later still count toward the beta cap until access actually ends
- upgrade page renders checkout CTA when beta is open
- upgrade page renders closed-beta waitlist state when beta is full
- waitlist submission saves authenticated user email
- duplicate waitlist submission does not create duplicate records
- Pro users still see billing management instead of waitlist messaging
- Stripe webhook-driven subscription end frees capacity and removes Pro access
- scheduled cancellation messaging is shown to affected Pro users

## Risks

- Enforcing the beta cap only in the template would allow direct checkout endpoint bypass.
- Counting historical Pro conversions instead of currently active Pro subscriptions would waste beta capacity.
- Treating scheduled cancellations as immediately inactive would free slots too early and oversubscribe the beta.
- Building custom cancellation logic in-app before stabilizing billing behavior would increase operational risk.
- Promising reopen timing too precisely in the UI would create support burden if the beta lasts longer than expected.

## Rollout Recommendation

Implement this rollout in this order:

1. Add Pro beta status computation and backend checkout enforcement.
2. Add authenticated waitlist persistence and upgrade-page full-state UI.
3. Ensure Stripe customer portal cancellation is enabled and configured for cancel-at-period-end.
4. Reflect scheduled-cancellation state in authenticated account/billing UI.
5. Verify webhook-driven downgrade and slot reopening behavior before opening the paid beta.

## Recommendation

Ship Pro as a controlled closed beta, not as a generally available paid plan.

Use the existing Stripe integration as the operational backbone:

- Stripe Checkout for upgrades when slots are available
- Stripe Customer Portal for self-serve cancellation
- Stripe webhooks as the final source of truth for subscription state

Keep Free open, cap Pro at 20 active subscriptions, store authenticated waitlist emails when the beta is full, and require end-of-cycle self-serve cancellation before treating the rollout as production-ready.
