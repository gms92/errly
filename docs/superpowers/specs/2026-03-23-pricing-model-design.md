# Errly — Pricing Model Design

**Date:** 2026-03-23
**Status:** Approved

---

## Context

Errly is a Java/Spring Boot SDK that automatically captures unhandled exceptions and sends real-time alerts. The product's core differentiator is simplicity: one Maven dependency, three lines of `application.yml`, zero annotation required.

Target market is global — developers and companies using Spring Boot in production, across all company sizes (individual developers, small startups, mid-size companies).

---

## Pricing Model

### Chosen Approach: Disruption by Price

Pricing significantly below market leaders (Sentry at $26/$80, Honeybadger at $26/$80) to drive adoption through simplicity and affordability. The free tier acts as a marketing channel — every developer who integrates Errly is a potential paying customer and word-of-mouth promoter.

Expected free-to-paid conversion rate for developer tools: 3–8%.

---

## Plans

| | **Free** | **Pro** | **Business** |
|---|---|---|---|
| **Price** | $0/mo | $9/mo | $19/mo |
| **Errors/month** | 5,000 | 50,000 | Unlimited |
| **Users per project** | 1 | Unlimited | Unlimited |
| **Projects** | Unlimited | Unlimited | Unlimited |
| **Data retention** | 7 days | 30 days | 90 days |
| **Email alerts** | ❌ | ✅ | ✅ |
| **Slack / Discord alerts** | ❌ | ❌ | ✅ |
| **Support** | Community | Email | Priority email |

---

## Error Counting

Errors are counted as **raw occurrences** (not deduplicated unique errors). This is the industry standard used by Sentry, Rollbar, and Airbrake.

- The same exception thrown 100 times = 100 occurrences counted
- Rationale: a production app with real traffic hits 5,000 occurrences quickly, creating natural and legitimate upgrade urgency

---

## Monthly Reset

The error counter resets on the **billing anniversary** — the same day of the month the user created their account (e.g., signed up on the 15th → resets every 15th). This is fairer than a calendar reset since every user gets a full cycle regardless of when they signed up.

---

## Limit Behavior

When a user approaches or hits their monthly error limit:

1. **At 80% of limit:** Warning banner shown in dashboard — *"You've used 4,000 of your 5,000 monthly errors."*
2. **At 100% of limit:**
   - New errors are **rejected** — the ingestion API returns **HTTP 429 (Too Many Requests)**, so the SDK can log locally that errors are being discarded
   - Persistent banner displayed in dashboard
   - **System email sent to account owner** — this email is a system notification, exempt from the "no email alerts" restriction on the Free plan. All users receive it regardless of plan.
   - Message framing: *"Your app generated 5,000 errors this month — Errly is working. Upgrade for $9/mo to keep monitoring."*

The 80% warning resets each billing cycle and is re-triggered every month.

---

## Upgrade Triggers

### Free → Pro
- Hits 5,000 errors/month and errors start being rejected
- Wants email alerts for exceptions
- Wants to add a teammate to the project (Free is limited to 1 user)

### Pro → Business
- Team wants alerts in Slack or Discord
- Needs 90-day data retention to investigate older bugs
- Company grows and needs unlimited users across multiple services

---

## Downgrade Behavior

When a user downgrades to a lower plan:

- **Data beyond the new retention limit is not deleted immediately.** Existing data remains accessible until it expires naturally under the previous plan's retention period.
- **Alert configurations** (Slack/Discord webhooks) are preserved in the database but disabled. If the user upgrades again, configurations are restored automatically.
- Downgrade takes effect at the end of the current billing cycle.

---

## Billing & Subscription Data Model

Subscription state is stored in a dedicated `subscriptions` table (not a simple field on the user), prepared for future Stripe integration.

Minimum fields:
- `user_id`
- `plan` — values: `free`, `pro`, `business`
- `billing_anchor_day` — day of month for counter reset and billing cycle
- `current_period_start`
- `current_period_end`
- `status` — values: `active`, `canceled`, `past_due`
- `payment_provider` — nullable, for future Stripe/LemonSqueezy integration
- `external_subscription_id` — nullable, Stripe subscription ID

---

## Billing Validation Strategy (Pre-Automation)

Before integrating a payment processor:

1. Charge manually via PayPal or bank transfer
2. Activate paid plan manually in the `subscriptions` table
3. Use direct customer conversations to gather feedback and validate willingness to pay
4. Automate billing with Stripe only after reaching 20+ paying customers

---

## Market Research Summary

| Tool | Free | Tier 1 | Tier 2 |
|---|---|---|---|
| **Sentry** | $0 / 5k errors | $26 / 50k errors | $80 / 50k + features |
| **Airbrake** | $0 / 7.5k errors | $17 / 25k errors | $53 / 100k errors |
| **Rollbar** | $0 / 5k errors | ~$12.50 / 25k errors | ~$35 / 100k errors |
| **Honeybadger** | $0 / 5k errors | $26 / 50k errors | $80 / 50k + features |
| **Errly** | $0 / 5k errors | $9 / 50k errors | $19 / unlimited |

Errly undercuts every competitor at the paid tier while matching the industry-standard free tier limits.

---

## Positioning

Errly does not compete with Sentry on features. The pitch is the opposite:

> *"Don't need everything Sentry offers? Stop paying for what you don't use. Errly does one thing: tells you when your Spring Boot app throws an exception — in seconds, by email or Slack."*

Target customer: Java/Spring Boot developer or team that wants fast exception visibility without the complexity and cost of a full observability platform.
