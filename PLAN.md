# Universal POS — Delivery Plan

**Last verified:** 2026-12-18  
**Goal:** Deliver a reliable Android POS for Kenyan merchants with secure merchant onboarding, Paystack-hosted payment collection, verified transaction records, receipts, and controlled payout setup.

## Current verified state

- **Android:** Gradle wrapper validation, JVM unit tests, and debug APK assembly pass. Android CI run #121 build job passed. Its Compose emulator test job is still running.
- **Latest debug APK:** GitHub Actions artifact `17206707044` from run #121. ZIP SHA-256: `0b088564e017f94b931b9e86d8a5882ebd5a34d0d818565dc4225c2ac26f5859`. Extracted APK SHA-256: `d31a421c5b05feb09a23fa2274cb0402a5647db58b6e11200a9a6bcfeaa7c499`. Artifact expires 2026-12-25.
- **Supabase:** Six Edge Functions are ACTIVE: `initialize-pos-payment` v5, `verify-pos-payment` v9, `paystack-webhook` v10, `paystack-return` v1, `submit-merchant-onboarding` v5, and `create-payout-destination` v4.
- **Backend CI:** Deno CI run #17 passed type-checking for every Edge Function.
- **Security:** Supabase security advisor reports zero security lints. Merchant clients can read only display-safe payout destination fields; the Paystack recipient token is server-only.
- **Database:** Payment history, webhook idempotency, refund tracking, provider channel, and payout-recipient constraints are present. At the last data check, merchant, payment, and event tables were empty; no real provider transaction has been performed.
- **Documentation:** `README.md` and `docs/OPERATIONS_RUNBOOK.md` describe the current scope, provider configuration, operational boundaries, and go-live checklist.

## Priority 0 — Build and regression baseline

- [x] Official Gradle wrapper verified; Android build toolchain aligned to compileSdk 37.
- [x] JVM unit tests pass.
- [x] Debug APK assembles and is uploaded as a CI artifact.
- [x] Six Compose instrumentation tests added for invalid/valid sale entry, KES minor-unit conversion, retryable verification failure, pending-receipt gating, authorized receipt sharing, and M-Pesa destination input.
- [ ] Complete the Android emulator instrumentation run. Latest run #121 has passed its build/unit-test job; emulator tests are still running.
- [ ] Install and test on a physical Android phone.

**Acceptance:** build and unit tests remain green, emulator tests pass, and physical-device smoke testing is recorded.

## Priority 1 — Authentication and merchant onboarding

- [x] Supabase Auth sign-up/sign-in, PKCE callback handling, sign-out, and Kenyan merchant validation.
- [x] Merchant profile creation trigger and RLS-scoped profile reads/updates.
- [x] Server-side onboarding submission and app routing for `incomplete`, `pending_review`, `approved`, and `suspended`.
- [ ] Add `universalpos://auth-callback` to the Supabase Auth redirect allowlist and verify email confirmation on a real device.
- [ ] Test with a real merchant account.
- [ ] Build a trusted admin review/approval console. Until then, merchant approval requires a trusted operator action outside the app.

## Priority 2 — Database, RLS, and data integrity

- [x] RLS is enabled on the public merchant, payment, event, and payout-destination tables.
- [x] Merchant payment/event reads are scoped to the authenticated merchant; payment lifecycle and audit writes are server-side.
- [x] Webhook event idempotency is backed by a unique database index.
- [x] Payout destination writes are server-side. Merchant clients can select only masked/display-safe columns, not the Paystack recipient token.
- [x] Payment method, raw provider channel, payment status, and payout status are stored separately.
- [ ] Run two-merchant RLS isolation tests and prove cross-merchant reads/writes are denied.
- [ ] Reconcile migration history before any `supabase db push`.

**Remote migration history currently contains:**
1. `20261217102951_auth_merchant_profile_trigger`
2. `20261218054051_harden_merchant_profile_trigger`
3. `20261218072653_paystack_event_contract`
4. `20261218073034_unique_merchant_payout_recipient`
5. `20261218073543_restrict_payout_destination_client_writes`
6. `20261218073702_record_paystack_provider_channel`
7. `20261218074154_add_payment_provider_channel` (idempotent history-parity migration)
8. `20261218074330_hide_payout_provider_recipient_ref`
9. `20261218074352_restrict_payout_destination_select_columns`

The original repository migrations `20261217140000_initial_pos_schema` and `20261217143000_harden_client_column_privileges` are not recorded in the remote migration history. Do not run `supabase db push` until this drift is safely baselined and reconciled.

## Priority 3 — Payment collection and provider lifecycle

- [x] Paystack hosted-checkout initialization from an approved merchant account.
- [x] Server-side payment verification against the stored reference, amount, currency, and provider result.
- [x] Android browser checkout launch and payment-return deep link.
- [x] Webhook signature validation using timestamped HMAC-SHA512, replay-window checks, constant-time comparison, and legacy-signature compatibility.
- [x] Duplicate webhook protection and audit-event recording.
- [x] Full and partial refund processing with cumulative refund amounts; missing/inconsistent refund amounts are flagged for reconciliation.
- [x] Checkout initialization cannot overwrite a faster webhook result; refund events delivered before charge-success cannot later be downgraded to paid.
- [x] Actual provider channel is stored separately; recognized channels are normalized to allowed payment-method values.
- [ ] Install Paystack test credentials and webhook signing secret in Supabase.
- [ ] Configure the Paystack webhook URL/events and verify delivery.
- [ ] Complete sandbox tests for success, failure, abandoned checkout, duplicate/out-of-order webhooks, partial/full refunds, and reconciliation.

## Priority 4 — History, receipts, and payout setup

- [x] RLS-scoped merchant transaction history, latest 30 records.
- [x] Display payment lifecycle and payout lifecycle separately.
- [x] Share receipts only for provider-authorized or settled transactions.
- [x] Register Kenya M-Pesa payout recipients through Paystack's server-side recipient API.
- [x] Store the provider recipient token server-side and show only a masked number in the app.
- [ ] Verify payout destinations separately. New destinations remain `pending`; recipient registration alone does not prove payout eligibility.
- [ ] Build an authorized admin workflow for payout-destination review.
- [ ] Implement transfer initiation, approval, webhook reconciliation, and payout receipts only after platform KYB and transfer eligibility are confirmed.
- [ ] Add bank payout recipients if required by the approved provider account.

## Priority 5 — Production readiness

- [x] Operations runbook covering secrets, webhooks, merchant approval, payments/refunds, payout restrictions, security boundaries, and go-live gates.
- [ ] Complete real-device, accessibility, offline/network recovery, and regression testing.
- [ ] Complete cross-merchant RLS tests.
- [ ] Complete privacy, PCI-scope, Paystack provider, and Kenya regulatory/compliance review.
- [ ] Provide a trusted admin approval workflow.
- [ ] Produce a signed release build and finalize support/incident procedures.

## Risks and blockers

- Paystack test/live secrets and webhook signing secret have not been verified as configured.
- Paystack dashboard webhook URL/events have not been configured or tested.
- Platform Paystack KYB and Kenya transfer eligibility are unverified. No live-money collection or disbursement is enabled.
- Supabase Auth redirect allowlist and real email-confirmation flow remain unverified.
- Merchant approval currently requires a trusted operator action outside the app; there is no in-app admin review console.
- Payout recipient registration is implemented, but new destinations remain pending and no transfer-initiation function exists.
- V1 is Paystack-hosted checkout, not direct Daraja M-Pesa STK Push, card-present/NFC, or SoftPOS.
- Migration history is out of sync; no `db push` until reconciliation.
- Cross-merchant RLS, real merchant login, real provider sandbox, and physical-device tests remain outstanding.
- A debug APK is not a signed production release.

## Change log

- **2026-12-18:** Added Supabase Auth, merchant onboarding, RLS-scoped merchant profiles, and server-side onboarding submission.
- **2026-12-18:** Added Paystack hosted checkout, server verification, return deep link, signed webhook handling, duplicate-event protection, and payment lifecycle state handling.
- **2026-12-18:** Added transaction history, provider-channel persistence, shareable receipts, full/partial refund handling, and race-safe payment/refund transitions.
- **2026-12-18:** Added M-Pesa payout-recipient registration. Locked payout destination writes and provider-token reads to server-side access; Supabase security advisor reports zero security lints.
- **2026-12-18:** Added Deno Edge Function type-check CI; latest run #17 passed.
- **2026-12-18:** Added Compose instrumentation tests and an Android emulator CI job. Latest Android run #121 build/unit-test job passed; emulator suite remains in progress.
- **2026-12-18:** Downloaded and verified the latest debug APK artifact #17206707044. Added `docs/OPERATIONS_RUNBOOK.md` and linked it from the README.
