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
- [x] Add Android CI using the committed Gradle 9.3.1 wrapper, AGP 9.1.1, Kotlin 2.4.21, and Android API 37. The wrapper JAR and distribution checksums are verified in CI.
- [x] Add the official Gradle 9.3.1 wrapper scripts/JAR, executable Unix script, and pinned distribution SHA-256. CI verifies the official wrapper JAR checksum and `./gradlew --version`.
- [x] Complete wrapper-based unit tests, debug APK assembly, and artifact upload. Android Build and Test run #32 passed all steps and uploaded `universal-pos-debug-apk` (14.5 MB; artifact expires 2026-12-25).
- [x] Add focused JVM unit tests for KES minor-unit parsing, payment-request validation, and Kenyan merchant-signup validation.
- **Acceptance:** CI build and tests pass from a fresh checkout; no secrets are committed. **Met:** wrapper checksum, wrapper launch, unit tests, APK assembly, and artifact upload passed on commit `978b20f` in Actions run #32.

### P1 — Complete the merchant app foundation
- [x] Move the merchant screen into `ui/PosHome.kt` and keep domain validation in `domain/PaymentRequestValidator.kt`.
- [x] Add a payment repository/data-access layer using the authenticated Supabase Functions client; secrets remain server-side.
- [x] Implement robust KES amount entry using integer minor units; reject zero, negatives, malformed values, excess decimals, and overflow.
- [ ] Add payment-method selection limited to the approved provider's enabled methods.
- [x] Add payment initialization, verification, pending, retryable failure, and provider-confirmed success UI states; offline behavior still needs device/network testing.
- **Acceptance:** merchant can create a valid payment request through the app's testable application flow; invalid input is blocked with clear feedback.

### P2 — Establish secure identity and backend integration
- [x] Locate and verify the existing Supabase project `Universal.pos` (`xpixrdmarckbnnxxjvba`, `ACTIVE_HEALTHY`); inspect its four public tables and RLS policies.
- [x] Inspect RLS policies and client grants: merchants can read only their own records; payment lifecycle/provider fields and transaction-event writes are not client-writable.
- [x] Harden `public.handle_new_merchant_profile()`: empty search path; revoke EXECUTE from PUBLIC, anon, and authenticated. The security advisor now reports zero security lints.
- [ ] Reconcile migration history before any `supabase db push`. The remote history contains `20261217102951_auth_merchant_profile_trigger` and `20261218054051_harden_merchant_profile_trigger`, but the repository's `20261217140000_initial_pos_schema` and `20261217143000_harden_client_column_privileges` are not recorded remotely.
- [x] Add Supabase Kotlin 3.9.0 client with Auth, Postgrest, and Functions; use the publishable key only in BuildConfig, PKCE, persisted sessions, and the `universalpos://auth-callback` deep link.
- [x] Implement merchant sign-up/sign-in repository and Compose screens, session routing, and sign-out. CI compiles the flow and passes the signup validation tests.
- [x] Add Android INTERNET permission and confirm the active Supabase publishable key is configured; no secret/service-role key is included in the app.
- [ ] Configure the Supabase Auth redirect allowlist for `universalpos://auth-callback` and verify email confirmation end to end.
- [x] Implement merchant profile read/update through RLS and app routing for `incomplete`, `pending_review`, `approved`, and `suspended` states. Android build and unit tests pass; live authenticated submission is still awaiting a real account test.
- [x] Deploy `submit-merchant-onboarding` Edge Function. It validates the user through `@supabase/server`, reads through the user-scoped client, and performs only the `incomplete` → `pending_review` transition with the admin client. Gateway JWT verification is disabled for the new API key model; the function middleware validates the user session.
- [ ] Complete transaction history and receipt data access using the publishable key only; keep Supabase secret and Paystack keys server-side.
- [ ] Run cross-merchant RLS isolation tests with two disposable test accounts. The live auth-trigger invocation test also remains outstanding.
- **Acceptance:** authenticated merchants can access only their own permitted records; security tests pass.

### P3 — Integrate an approved payment provider
- [x] Research Kenya provider fit. **Paystack is the primary integration candidate.** Official Kenya documentation supports hosted checkout and native app integrations; its Kenya Virtual Terminal supports cards, M-Pesa, Airtel Money, Apple Pay, and PesaLink without dedicated hardware. Kenya transfers support bank and M-Pesa recipients. Transfers require a registered business. The physical Paystack Terminal hardware offering is not currently listed for Kenya.
- [ ] Verify the platform's Paystack business onboarding, KYB approval, transfer eligibility, and sandbox credentials. Confirm the merchant settlement model before enabling subaccounts or transfers.
- [x] Add server-side Paystack hosted-checkout initialization, server verification, webhook signature verification (current timestamped and legacy signatures), replay protection, duplicate-event checks, and transaction status updates in Edge Functions. Android checkout/verification screens and payment-return deep link are connected in source. Provider credentials, webhook secret, deployed-function state, and a real sandbox transaction remain unverified; no live-money claim is enabled.
- [ ] Keep authorization, settlement, refund, and payout statuses distinct. Authorization is represented separately from settlement; refund handling and end-to-end transition tests remain incomplete.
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

- Supabase Kotlin 3.9.0 brings AndroidX Lifecycle 2.11, requiring compileSdk 37 / AGP 9.1.0. The toolchain is now AGP 9.1.1, Gradle 9.3.1, Kotlin 2.4.21, and API 37. The SDK Manager's `android-37.0` package name is handled by a CI symlink; the latest onboarding CI run passed tests, APK assembly, and artifact upload.
- Supabase migration history is out of sync with the repository. Do not run `supabase db push` until the two unrecorded schema migrations are safely baselined/reconciled.
- Paystack is the researched primary candidate. The five Edge Functions are ACTIVE in Supabase (initialize v2, verify v3, webhook v2, return v1, merchant onboarding v4). Their secrets, webhook delivery, KYB approval, transfer eligibility, and sandbox credentials are not verified. No live-money flow may be enabled before approval.
- Latest GitHub Actions run #29 failed at Kotlin compilation in `PosHome.kt:299` because a nullable reference was captured in a callback. The source was corrected in commit `978b20f`; a new CI run is required before marking the build green.
- The auth trigger remains attached to `auth.users`; its function ACL and search path are hardened and security lints are zero. A synthetic auth-user insert test was blocked by the execution safety layer, so trigger execution is not yet end-to-end verified.
- Five unused-index performance notices are expected while all four tables are empty; do not remove indexes before usage data exists.
- Card-present SoftPOS requires specific acquirer/provider approval and certified SDK/hardware. V1 must not imply NFC card-reader capability.

## Change log

- 2026-12-18: Created the plan after inspecting the repository README, Android app, Gradle configuration, and Supabase migrations.
- 2026-12-18: Added the KES payment-request validator, five JUnit test cases, and Android CI workflow. Standalone Kotlin smoke test passed 20 checks; all five test methods also compiled and passed in a local Kotlin harness. The first Actions run failed in SDK setup; setup-android v4 fixed that. The next run found missing palette constants after the UI split; those were restored. GitHub Actions run #26 then passed all unit tests and assembled the debug APK.
- 2026-12-18: Integrated the validator into the merchant payment-review screen. Valid input is formatted from integer minor units; invalid input is rejected. The UI explicitly states that nothing is sent or charged because processing is not connected.
- 2026-12-18: Moved the merchant Compose screen into `ui/PosHome.kt`; `MainActivity` now only configures the app theme and hosts the screen. Added vertical scrolling for compact screens.
- 2026-12-18: Located the existing `Universal.pos` Supabase project under the BinX account. Confirmed it is healthy, has four RLS-enabled public tables, no Edge Functions, and no records. Verified merchant RLS policies and client column grants. Retrieved the active publishable key metadata (no secret key was accessed).
- 2026-12-18: Added Android INTERNET permission for upcoming HTTPS auth/API calls.
- 2026-12-18: Hardened `public.handle_new_merchant_profile()` with an empty search path and revoked EXECUTE from PUBLIC, anon, and authenticated. Verified the auth trigger remains present, clients cannot execute the function, and Supabase security advisors return zero security lints. Added the matching migration file to GitHub.
- 2026-12-18: Added the official Gradle 9.3.1 wrapper, upgraded AGP/Kotlin/compileSdk to satisfy Supabase 3.9.0's AndroidX Lifecycle 2.11 metadata, and fixed the API 37.0 SDK package path. The current merchant-auth CI run passed wrapper verification, JUnit tests, APK assembly, and artifact upload.
- 2026-12-18: Added Supabase Auth/Postgrest/Functions client, PKCE deep-link handling, merchant sign-up/sign-in UI and repository, sign-out, and Kenyan merchant-signup validation. Added RLS-scoped merchant profile read/update, app-side status routing, and the deployed `submit-merchant-onboarding` Edge Function. The onboarding CI run passed wrapper verification, JUnit tests, APK assembly, and artifact upload. Live email confirmation and authenticated profile submission remain unverified until the redirect allowlist is configured and a real merchant test account is used.
- 2026-12-18: Researched Paystack's Kenya fit and selected it as the primary integration candidate, subject to business KYB and sandbox credentials. Official docs: https://paystack.com/docs/v2/ke/payments/ ; https://paystack.com/docs/v2/ke/payments/in-person ; https://paystack.com/docs/v2/ke/disbursements/ .
- 2026-12-18: Confirmed current Paystack webhooks use the separate `Paystack-Signature` signing secret (`whsec_`) with timestamp + raw-body HMAC-SHA512 and a 300-second replay window; `X-Paystack-Signature` is deprecated. Official docs: https://paystack.com/docs/v2/ke/developer-tools/integration/webhooks .
- 2026-12-18: Added ignore rules for local `.env` files and Supabase Function secrets; verified the rules with `git check-ignore` in a clean temporary repository.

- 2026-12-18: Added server-side Paystack checkout initialization, provider verification, signed webhook handling, browser return page, Android payment repository, checkout/verification states, and Android payment deep-link routing. Confirmed five Supabase Edge Functions are ACTIVE. Latest Android CI run #29 exposed one nullable-reference compile error; fixed in commit `978b20f`. Re-run CI before marking P0 acceptance complete. No real Paystack transaction or provider-secret validation has been performed.

- 2026-12-18: Queried the live Supabase schema and found `transaction_events` has no `event_source` column. Removed that unsupported field from all three payment audit writers and redeployed initialize v2, verify v3, and webhook v2 successfully. Android CI run #32 passed JUnit tests and was assembling the debug APK at the latest check; final workflow completion is still pending.

- 2026-12-18: Android Build and Test run #32 completed successfully: wrapper validation, all unit tests, debug APK assembly, and artifact upload passed. The APK artifact is available from Actions run 50248057478 until 2026-12-25. This validates compilation/tests only; physical-device and live-provider testing remain outstanding.
