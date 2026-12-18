# Universal POS — Delivery Plan

**Product goal:** Deliver a reliable, Kenya-first merchant point-of-sale app that can create payment requests, record provider-confirmed payment outcomes, issue receipts, and support merchant payouts without handling raw card credentials.

**Release rule:** No live-money claim, payment success state, or payout completion may be shown without verified server-side provider confirmation. Sandbox and demo states must be unmistakable. Never store PAN, CVV, PIN, magnetic-stripe data, or raw card credentials.

## Baseline (2026-12-18)

- Repository: `stecy-dev443/universal-pos`
- Default branch: `main`
- Existing Android project: Kotlin + Jetpack Compose scaffold.
- Existing app screen: single merchant payment-request preview; the button explicitly says payment processing is not connected.
- Existing Supabase migrations: merchant profiles, payout destinations, payment transactions, transaction events, RLS, and tightened client column privileges.
- No `PLAN.md` existed before this file.
- No verified Android build, automated tests, live Supabase connection, payment provider integration, KYC approval flow, receipt delivery, or production release has been established in this audit.
- README explicitly says live collections/payouts and production onboarding are not enabled.

## Prioritized tasks

### P0 — Make the project reproducibly buildable and testable
- [ ] Inspect all project files, Android Gradle configuration, wrapper, CI, and existing tests.
- [ ] Ensure a committed Gradle wrapper and a CI workflow can build and run available tests.
- [ ] Add focused tests for money parsing/formatting and payment-request validation.
- **Acceptance:** clean CI build and tests pass from a fresh checkout; no secrets are committed.

### P1 — Complete the merchant app foundation
- [ ] Separate UI, domain validation, and data access from the single activity.
- [ ] Implement robust KES amount entry (minor-unit integer storage; reject zero, negatives, malformed values, and overflow).
- [ ] Add clear payment-method selection only for methods supported by the selected provider.
- [ ] Add loading, retry, offline, and error states; do not fabricate transaction success.
- **Acceptance:** merchant can create a valid payment request through the app's testable application flow; invalid input is blocked with clear feedback.

### P2 — Establish secure identity and backend integration
- [ ] Verify Supabase project availability and apply migrations in a controlled environment.
- [ ] Implement merchant sign-in/session handling and profile onboarding.
- [ ] Connect app data access using public client credentials only; keep service-role/provider secrets server-side.
- [ ] Test RLS isolation and ensure merchants cannot alter payment lifecycle or provider verification fields.
- **Acceptance:** authenticated merchants can access only their own permitted records; security tests pass.

### P3 — Integrate an approved payment provider
- [ ] Select a provider only after confirming Kenya availability, merchant onboarding requirements, sandbox access, supported payment methods, hosted card collection/SDK, webhooks, refunds, settlement reporting, and payout rails.
- [ ] Implement server-side payment creation, signed webhook verification, idempotency, status transitions, and reconciliation.
- [ ] Keep authorization, settlement, refund, and payout statuses distinct.
- **Acceptance:** sandbox end-to-end tests prove request → provider checkout → verified webhook → transaction state; duplicate/out-of-order webhooks are safe.

### P4 — Transactions, receipts, and payouts
- [ ] Show transaction history and accurate status details.
- [ ] Generate/share receipts from confirmed transaction data.
- [ ] Add merchant payout destination setup and verification.
- [ ] Implement payouts only through an approved provider flow with reconciliation and audit events.
- **Acceptance:** receipts and payout states match provider-confirmed records; merchants cannot mark transactions or payouts as paid.

### P5 — Release readiness
- [ ] Add security, accessibility, device, network-failure, and regression tests.
- [ ] Complete privacy, PCI-scope, provider, and Kenya regulatory/compliance review.
- [ ] Produce signed release build, operational runbook, and support guidance.
- **Acceptance:** documented end-to-end test evidence, clean release build, no unresolved critical/high security issues, and explicit provider/compliance approval.

## Risks and blockers

- Payment provider is not selected or verified; live processing cannot be implemented safely until provider capabilities and approval requirements are confirmed.
- Supabase project credentials/environment and migration application status are not verified by this repository audit.
- Android SDK/build execution has not yet been verified in this session.
- Card-present SoftPOS requires specific acquirer/provider approval and certified SDK/hardware; it must not be implied by a generic card checkout screen.

## Change log

- 2026-12-18: Created this plan after inspecting the repository README, Android activity/build configuration, and both initial Supabase migrations. No implementation status is assumed without test evidence.
