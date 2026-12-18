# Universal POS — Delivery Plan

**Product goal:** Deliver a reliable, Kenya-first merchant point-of-sale app that can create payment requests, record provider-confirmed payment outcomes, issue receipts, and support merchant payouts without handling raw card credentials.

**Release rule:** No live-money claim, payment success state, or payout completion may be shown without verified server-side provider confirmation. Sandbox and demo states must be unmistakable. Never store PAN, CVV, PIN, magnetic-stripe data, or raw card credentials.

## Baseline (2026-12-18)

- Repository: `stecy-dev443/universal-pos`
- Default branch: `main`
- Existing Android project: Kotlin + Jetpack Compose scaffold.
- Existing app screen: merchant payment-request preview; payment processing is not connected.
- Existing Supabase schema: merchant profiles, payout destinations, payment transactions, transaction events, RLS, and client column restrictions.
- The app is not yet production-ready: Android build/JUnit execution, merchant authentication, payment provider integration, receipts, and production release remain unverified or incomplete.

## Prioritized tasks

### P0 — Make the project reproducibly buildable and testable
- [x] Inspect the README, Android entry screen, manifest, Gradle configuration, and Supabase migrations; confirm no wrapper, CI workflow, or test sources existed at baseline.
- [ ] Add a committed Gradle wrapper and verify the Android CI workflow builds and runs tests on the latest commit. The workflow exists, but the first run failed in Android SDK setup before Gradle ran. The action was updated to setup-android v4. The first compile run then exposed missing palette constants after the UI file split; those constants have been restored, and the next run is pending.
- [x] Add focused JVM unit tests for KES minor-unit parsing and payment-request validation.
- **Acceptance:** clean CI build and tests pass from a fresh checkout; no secrets are committed.

### P1 — Complete the merchant app foundation
- [x] Move the merchant screen into `ui/PosHome.kt` and keep domain validation in `domain/PaymentRequestValidator.kt`.
- [ ] Add a repository/data-access layer after merchant authentication and backend access are ready.
- [x] Implement robust KES amount entry using integer minor units; reject zero, negatives, malformed values, excess decimals, and overflow.
- [ ] Add payment-method selection limited to the approved provider's enabled methods.
- [ ] Add loading, retry, offline, and error states without ever fabricating transaction success.
- **Acceptance:** merchant can create a valid payment request through the app's testable application flow; invalid input is blocked with clear feedback.

### P2 — Establish secure identity and backend integration
- [x] Locate and verify the existing Supabase project `Universal.pos` (`xpixrdmarckbnnxxjvba`, `ACTIVE_HEALTHY`); inspect its four public tables and RLS policies.
- [x] Inspect RLS policies and client grants: merchants can read only their own records; payment lifecycle/provider fields and transaction-event writes are not client-writable.
- [x] Harden `public.handle_new_merchant_profile()`: empty search path; revoke EXECUTE from PUBLIC, anon, and authenticated. The security advisor now reports zero security lints.
- [ ] Reconcile migration history before any `supabase db push`. The remote history contains `20261217102951_auth_merchant_profile_trigger` and `20261218054051_harden_merchant_profile_trigger`, but the repository's `20261217140000_initial_pos_schema` and `20261217143000_harden_client_column_privileges` are not recorded remotely.
- [ ] Implement merchant sign-in/session handling and profile onboarding.
- [x] Add Android INTERNET permission and confirm an active Supabase publishable key is available for client use (key value is not copied into source yet).
- [ ] Connect app data access using a publishable key only; keep Supabase secret and Paystack keys server-side.
- [ ] Run cross-merchant RLS isolation tests with two disposable test accounts. The live auth-trigger invocation test also remains outstanding.
- **Acceptance:** authenticated merchants can access only their own permitted records; security tests pass.

### P3 — Integrate an approved payment provider
- [x] Research Kenya provider fit. **Paystack is the primary integration candidate.** Official Kenya documentation supports hosted checkout and native app integrations; its Kenya Virtual Terminal supports cards, M-Pesa, Airtel Money, Apple Pay, and PesaLink without dedicated hardware. Kenya transfers support bank and M-Pesa recipients. Transfers require a registered business. The physical Paystack Terminal hardware offering is not currently listed for Kenya.
- [ ] Verify the platform's Paystack business onboarding, KYB approval, transfer eligibility, and sandbox credentials. Confirm the merchant settlement model before enabling subaccounts or transfers.
- [ ] Implement server-side payment creation, signed webhook verification, idempotency, status transitions, and reconciliation. Use Paystack's current `Paystack-Signature` scheme: HMAC-SHA512 over timestamp + raw body, 300-second replay window, constant-time comparison; support deprecated `X-Paystack-Signature` only during migration. Keep both `PAYSTACK_SECRET_KEY` and `PAYSTACK_WEBHOOK_SECRET` server-side.
- [ ] Keep authorization, settlement, refund, and payout statuses distinct.
- **Acceptance:** sandbox end-to-end tests prove request → provider checkout → verified webhook → transaction state; duplicate/out-of-order webhooks are safe.

### P4 — Transactions, receipts, and payouts
- [ ] Show transaction history and accurate status details.
- [ ] Generate/share receipts from confirmed transaction data.
- [ ] Add merchant payout destination setup and verification, limited to provider-supported payout rails.
- [ ] Implement payouts only through an approved provider flow with reconciliation and audit events.
- **Acceptance:** receipts and payout states match provider-confirmed records; merchants cannot mark transactions or payouts as paid.

### P5 — Release readiness
- [ ] Add security, accessibility, device, network-failure, and regression tests.
- [ ] Complete privacy, PCI-scope, provider, and Kenya regulatory/compliance review.
- [ ] Produce signed release build, operational runbook, and support guidance.
- **Acceptance:** documented end-to-end test evidence, clean release build, no unresolved critical/high security issues, and explicit provider/compliance approval.

## Risks and blockers

- Android SDK/build execution is not verified. The first GitHub Actions run failed before Gradle compilation because setup-android v3 attempted to install Google's retired `tools` SDK package. The v4 action now installs the SDK successfully. The first compile then caught missing palette constants after the UI split; these have been restored. A new run is pending. The local container has no Gradle installation and cannot resolve github.com.
- Supabase migration history is out of sync with the repository. Do not run `supabase db push` until the two unrecorded schema migrations are safely baselined/reconciled.
- Paystack is the researched primary candidate, but the platform's merchant account, KYB approval, transfer eligibility, and sandbox credentials are not verified. No live-money flow may be enabled before approval.
- The auth trigger remains attached to `auth.users`; its function ACL and search path are hardened and security lints are zero. A synthetic auth-user insert test was blocked by the execution safety layer, so trigger execution is not yet end-to-end verified.
- Five unused-index performance notices are expected while all four tables are empty; do not remove indexes before usage data exists.
- Card-present SoftPOS requires specific acquirer/provider approval and certified SDK/hardware. V1 must not imply NFC card-reader capability.

## Change log

- 2026-12-18: Created the plan after inspecting the repository README, Android app, Gradle configuration, and Supabase migrations.
- 2026-12-18: Added the KES payment-request validator, five JUnit test cases, and Android CI workflow. Standalone Kotlin smoke test passed 20 checks; all five test methods also compiled and passed in a local Kotlin harness. The first Actions run failed in SDK setup; setup-android v4 fixed that. The next CI run reached Kotlin compilation and found missing palette constants after the UI split. The palette constants were restored; the next run is pending. Full Android build and JUnit execution remain unverified.
- 2026-12-18: Integrated the validator into the merchant payment-review screen. Valid input is formatted from integer minor units; invalid input is rejected. The UI explicitly states that nothing is sent or charged because processing is not connected.
- 2026-12-18: Moved the merchant Compose screen into `ui/PosHome.kt`; `MainActivity` now only configures the app theme and hosts the screen. Added vertical scrolling for compact screens.
- 2026-12-18: Located the existing `Universal.pos` Supabase project under the BinX account. Confirmed it is healthy, has four RLS-enabled public tables, no Edge Functions, and no records. Verified merchant RLS policies and client column grants. Retrieved the active publishable key metadata (no secret key was accessed).
- 2026-12-18: Added Android INTERNET permission for upcoming HTTPS auth/API calls.
- 2026-12-18: Hardened `public.handle_new_merchant_profile()` with an empty search path and revoked EXECUTE from PUBLIC, anon, and authenticated. Verified the auth trigger remains present, clients cannot execute the function, and Supabase security advisors return zero security lints. Added the matching migration file to GitHub.
- 2026-12-18: Researched Paystack's Kenya fit and selected it as the primary integration candidate, subject to business KYB and sandbox credentials. Official docs: https://paystack.com/docs/v2/ke/payments/ ; https://paystack.com/docs/v2/ke/payments/in-person ; https://paystack.com/docs/v2/ke/disbursements/ .\n- 2026-12-18: Confirmed current Paystack webhooks use the separate `Paystack-Signature` signing secret (`whsec_`) with timestamp + raw-body HMAC-SHA512 and a 300-second replay window; `X-Paystack-Signature` is deprecated. Official docs: https://paystack.com/docs/v2/ke/developer-tools/integration/webhooks .
- 2026-12-18: Added ignore rules for local `.env` files and Supabase Function secrets; verified the rules with `git check-ignore` in a clean temporary repository.
