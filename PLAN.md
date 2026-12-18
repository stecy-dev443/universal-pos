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
- Android build/JUnit execution is still unverified. The dedicated Supabase project is live and has the expected schema, but no Edge Functions or payment provider integration are deployed. No KYC approval flow, receipt delivery, or production release has been established.
- README explicitly says live collections/payouts and production onboarding are not enabled.

## Prioritized tasks

### P0 — Make the project reproducibly buildable and testable
- [x] Inspect the existing README, Android entry screen, manifest, Gradle configuration, and Supabase migrations; confirm no wrapper, CI workflow, or test sources were present.
- [ ] Add a committed Gradle wrapper and verify the Android CI workflow builds and runs tests on the latest commit. (CI workflow added; first run failed during SDK setup before compilation. Updated the SDK setup action; latest commit has no reported run yet.)
- [x] Add focused JVM unit tests for KES minor-unit parsing and payment-request validation.
- **Acceptance:** clean CI build and tests pass from a fresh checkout; no secrets are committed.

### P1 — Complete the merchant app foundation
- [x] Move the merchant screen into a dedicated UI file and keep domain validation in a separate domain module.
- [ ] Add a repository/data-access layer when the Supabase environment is verified.
- [x] Implement robust KES amount entry through the tested validator (minor-unit integer storage; reject zero, negatives, malformed values, excess decimals, and overflow).
- [ ] Add clear payment-method selection only for methods supported by the selected provider.
- [ ] Add loading, retry, offline, and error states; do not fabricate transaction success.
- **Acceptance:** merchant can create a valid payment request through the app's testable application flow; invalid input is blocked with clear feedback.

### P2 — Establish secure identity and backend integration
- [x] Locate and verify the existing dedicated Supabase project (`Universal.pos`, `xpixrdmarckbnnxxjvba`, `ACTIVE_HEALTHY`) and inspect its four public tables and RLS policies.
- [ ] Reconcile migration history before any `supabase db push`: the database records `20261217102951_auth_merchant_profile_trigger` and `20261218054051_harden_merchant_profile_trigger`, but the repository's `20261217140000_initial_pos_schema` and `20261217143000_harden_client_column_privileges` are not recorded in the database history. Do not push migrations until this drift is safely repaired.
- [ ] Implement merchant sign-in/session handling and profile onboarding.
- [ ] Connect app data access using public client credentials only; keep service-role/provider secrets server-side.
- [x] Inspect RLS policies and client grants: merchants can read only their own records; transaction status/provider fields and event inserts are not client-writable.
- [ ] Run cross-merchant RLS isolation tests with two disposable test accounts before production.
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

- Paystack is the researched primary candidate, but the platform's merchant account, KYB approval, transfer eligibility, and sandbox credentials are not verified. Do not process live money until these are approved.
- No Universal POS Supabase project is present in the connected Primary Supabase account's project list (only AURUM AI and PROJECT NEXUS are listed). Creating a new project requires the owner to choose an organization; no POS database has been created or modified.
- Android SDK/build execution has not yet been verified in this session. The first Actions run failed before Gradle compilation because setup-android v3 attempted to install Google's retired `tools` SDK package. The workflow now uses setup-android v4. GitHub has not reported a run for the newer commit or PR #2; the container cannot resolve github.com and has no Gradle installation, so full Android build verification remains blocked.\n- The auth trigger function's live ACL and `search_path` have been hardened and the Supabase security advisor now reports zero security lints. The trigger remains attached to `auth.users`, but a synthetic auth-user insert test was blocked by the execution safety layer; trigger execution is therefore not yet end-to-end verified. The first Actions run failed before Gradle compilation because setup-android v3 attempted to install Google's retired `tools` SDK package. The workflow now uses setup-android v4. GitHub has not reported a run for the newer commit or PR #2; the container cannot resolve github.com and has no Gradle installation, so full Android build verification remains blocked.
- Card-present SoftPOS requires specific acquirer/provider approval and certified SDK/hardware; it must not be implied by a generic card checkout screen.

## Change log

- 2026-12-18: Created this plan after inspecting the repository README, Android activity/build configuration, and both initial Supabase migrations. No implementation status is assumed without test evidence.
- 2026-12-18: Located the existing `Universal.pos` Supabase project under the BinX account; confirmed it is healthy, has four RLS-enabled public tables, no Edge Functions, and no rows. Verified the merchant RLS policies and client column grants.
- 2026-12-18: Hardened `public.handle_new_merchant_profile()` with an empty search path and revoked EXECUTE from PUBLIC, anon, and authenticated. Verified the auth trigger remains present, anon/authenticated cannot execute the function, and Supabase security advisors return zero lints. The function change is recorded in migration `20261218054051` and committed to GitHub.\n- 2026-12-18: Researched Paystack's Kenya product fit and selected it as the primary integration candidate, subject to platform KYB and credentials. Official docs: https://paystack.com/docs/v2/ke/payments/ ; https://paystack.com/docs/v2/ke/payments/in-person ; https://paystack.com/docs/v2/ke/disbursements/ .\n- 2026-12-18: Moved the merchant Compose screen into `ui/PosHome.kt`; `MainActivity` now only configures the app theme and hosts the screen.
- 2026-12-18: Integrated the domain validator into the merchant payment-review screen. Valid input is formatted from integer minor units; invalid item/amount input is rejected. The UI explicitly states that no request is sent or charged because processing is not connected.
- 2026-12-18: Added a pure Kotlin payment-request validator, JUnit cases, and an Android CI workflow. Standalone Kotlin smoke test passed 20 cases (4 valid amount inputs, 12 invalid amount inputs, 4 request validation cases). The first GitHub Actions run failed in Android SDK setup because the v3 action attempted to install the retired `tools` package before Gradle ran. Updated the workflow to setup-android v4 and opened PR #2 to exercise the corrected workflow. No run is reported for the latest push or PR; full Android build and JUnit execution remain unverified.
