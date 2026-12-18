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
- [x] Complete wrapper-based unit tests, debug APK assembly, and artifact upload. Android Build and Test run #93 passed wrapper validation, all unit tests, debug APK assembly, and artifact upload for the current payment/history/payout/refund code. The `universal-pos-debug-apk` artifact is 14.5 MB and expires 2026-12-25.
- [x] Add focused JVM unit tests for KES minor-unit parsing, payment-request validation, and Kenyan merchant-signup validation.
- **Acceptance:** CI build and tests pass from a fresh checkout; no secrets are committed. **Met:** wrapper checksum, wrapper launch, unit tests, APK assembly, and artifact upload passed on commit `e3df77e` in Actions run #93. Verified artifact `17206321575`; ZIP SHA-256 `d6afc26955740e9e5d62c2bb589271bf7703810baeb087840fda7b5f00624263`; extracted APK SHA-256 `f4c0c81a4301f5ee35f560f1e1d786dfce8cca968b8307f5e7585d2fc62385ea`.

### P1 — Complete the merchant app foundation
- [x] Move the merchant screen into `ui/PosHome.kt` and keep domain validation in `domain/PaymentRequestValidator.kt`.
- [x] Add a payment repository/data-access layer using the authenticated Supabase Functions client; secrets remain server-side.
- [x] Implement robust KES amount entry using integer minor units; reject values below KES 1.00, negatives, malformed values, excess decimals, and overflow.
- [ ] Add payment-method selection limited to the approved provider's enabled methods.
- [x] Add payment initialization, verification, pending, retryable failure, and provider-confirmed success UI states; offline behavior still needs device/network testing.
- **Acceptance:** merchant can create a valid payment request through the app's testable application flow; invalid input is blocked with clear feedback.

### P2 — Establish secure identity and backend integration
- [x] Locate and verify the existing Supabase project `Universal.pos` (`xpixrdmarckbnnxxjvba`, `ACTIVE_HEALTHY`); inspect its four public tables and RLS policies.
- [x] Inspect RLS policies and client grants: merchants can read only their own records; payment lifecycle/provider fields and transaction-event writes are not client-writable.
- [x] Harden `public.handle_new_merchant_profile()`: empty search path; revoke EXECUTE from PUBLIC, anon, and authenticated. The security advisor now reports zero security lints, and merchant clients can read only masked payout destination fields (not the Paystack recipient token).
- [ ] Reconcile migration history before any `supabase db push`. The remote history contains `20261217102951_auth_merchant_profile_trigger`, `20261218054051_harden_merchant_profile_trigger`, `20261218072653_paystack_event_contract`, `20261218073034_unique_merchant_payout_recipient`, and `20261218073543_restrict_payout_destination_client_writes`, `20261218073702_record_paystack_provider_channel`, `20261218074154_add_payment_provider_channel` (idempotent history-parity repair), `20261218074330_hide_payout_provider_recipient_ref`, and `20261218074352_restrict_payout_destination_select_columns`. The latter revokes table-wide SELECT and grants only display-safe columns; the earlier token-only revoke is retained as an idempotent hardening step. The repository's `20261217140000_initial_pos_schema` and `20261217143000_harden_client_column_privileges` are not recorded remotely. Do not push until the baseline is reconciled; the existing `paystack_event_contract` migration already includes the `paystack_checkout` method.
- [x] Add Supabase Kotlin 3.9.0 client with Auth, Postgrest, and Functions; use the publishable key only in BuildConfig, PKCE, persisted sessions, and the `universalpos://auth-callback` deep link.
- [x] Implement merchant sign-up/sign-in repository and Compose screens, session routing, and sign-out. CI compiles the flow and passes the signup validation tests.
- [x] Add Android INTERNET permission and confirm the active Supabase publishable key is configured; no secret/service-role key is included in the app.
- [ ] Configure the Supabase Auth redirect allowlist for `universalpos://auth-callback` and verify email confirmation end to end.
- [x] Implement merchant profile read/update through RLS and app routing for `incomplete`, `pending_review`, `approved`, and `suspended` states. Android build and unit tests pass; live authenticated submission is still awaiting a real account test.
- [x] Deploy `submit-merchant-onboarding` Edge Function. It validates the user through `@supabase/server`, reads through the user-scoped client, and performs only the `incomplete` → `pending_review` transition with the admin client. Gateway JWT verification is disabled for the new API key model; the function middleware validates the user session.
- [x] Complete transaction history and receipt data access using the publishable key only; keep Supabase secret and Paystack keys server-side. Recent transaction reads are merchant-filtered and RLS-protected.
- [ ] Run cross-merchant RLS isolation tests with two disposable test accounts. The live auth-trigger invocation test also remains outstanding.
- **Acceptance:** authenticated merchants can access only their own permitted records; security tests pass.

### P3 — Integrate an approved payment provider
- [x] Research Kenya provider fit. **Paystack is the primary integration candidate.** Official Kenya documentation supports hosted checkout and native app integrations; its Kenya Virtual Terminal supports cards, M-Pesa, Airtel Money, Apple Pay, and PesaLink without dedicated hardware. Kenya transfers support bank and M-Pesa recipients. Transfers require a registered business. The physical Paystack Terminal hardware offering is not currently listed for Kenya.
- [ ] Verify the platform's Paystack business onboarding, KYB approval, transfer eligibility, and sandbox credentials. Confirm the merchant settlement model before enabling subaccounts or transfers.
- [x] Add server-side Paystack hosted-checkout initialization, server verification, webhook signature verification (current timestamped and legacy signatures), replay protection, duplicate-event checks, amount/currency matching, and transaction status updates. Android checkout/verification screens and payment-return deep link are connected. The raw provider channel is stored separately; known provider channels are normalized into the allowed payment-method values. Six Edge Functions are ACTIVE: initialize v4, verify v8, webhook v6, return v1, merchant onboarding v5, and M-Pesa payout destination v3. Deno CI run #9 passed type-checking for every function. Provider credentials, webhook secret, KYB approval, and a real sandbox transaction remain unverified; no live-money claim is enabled.
- [x] Keep authorization, settlement, refund, and payout statuses distinct in the data model and merchant transaction display. Full and partial refunds are reconciled from signed provider webhooks with cumulative refund totals; missing refund amounts are flagged for manual reconciliation. Automated payout transitions and end-to-end provider transition tests remain incomplete.
- **Acceptance:** sandbox end-to-end tests prove request → provider checkout → verified webhook → transaction state; duplicate/out-of-order webhooks are safe.

### P4 — Transactions, receipts, and payouts
- [x] Show the 30 most recent merchant-owned transactions with accurate provider lifecycle statuses (including partial/full refunds) and a separate payout lifecycle status.
- [x] Generate/share text receipts only for provider-authorized or settled transactions; receipts distinguish authorization from settlement.
- [x] Add merchant M-Pesa payout destination setup and saved destination list. The server registers recipients with Paystack and stores only a masked number plus provider token; destination creation is not a payout.
- [ ] Implement payouts only through an approved provider flow with reconciliation and audit events.
- **Acceptance:** receipts and payout states match provider-confirmed records; merchants cannot mark transactions or payouts as paid.

### P5 — Release readiness
- [x] Add Compose UI regression tests for invalid/valid sale entry, retryable verification failure, M-Pesa destination validation, and receipt gating/sharing. Android emulator run #110 has passed the build/unit-test job and is executing the Compose instrumentation suite; run #112 is queued/running the same emulator suite.
- [ ] Complete real-device testing, broader accessibility coverage, cross-merchant RLS isolation, and provider/network failure tests.
- [ ] Complete privacy, PCI-scope, provider, and Kenya regulatory/compliance review.
- [x] Write the operations runbook covering provider secrets, webhooks, merchant approval, payments/refunds, payout restrictions, security boundaries, and go-live gates.
- [ ] Produce a signed release build and finalize support/incident guidance.
- **Acceptance:** documented end-to-end test evidence, clean release build, no unresolved critical/high security issues, and explicit provider/compliance approval.

## Risks and blockers

- Supabase Kotlin 3.9.0 brings AndroidX Lifecycle 2.11, requiring compileSdk 37 / AGP 9.1.0. The toolchain is now AGP 9.1.1, Gradle 9.3.1, Kotlin 2.4.21, and API 37. The SDK Manager's `android-37.0` package name is handled by a CI symlink; the latest onboarding CI run passed tests, APK assembly, and artifact upload.
- Supabase migration history is out of sync with the repository. Do not run `supabase db push` until the two unrecorded schema migrations are safely baselined/reconciled.
- Paystack is the researched primary candidate. Six Edge Functions are ACTIVE in Supabase (initialize v4, verify v8, webhook v8, return v1, merchant onboarding v5, create-payout-destination v2). The Paystack secret/webhook secret, webhook delivery, KYB approval, transfer eligibility, and sandbox credentials are not verified. No live-money flow may be enabled before approval.
- GitHub Actions run #93 passed wrapper validation, JUnit tests, debug APK assembly, and artifact upload for commit `e3df77e`. Artifact `17206321575` is available until 2026-12-25.
- At the latest database check, merchant_profiles, payment_transactions, and transaction_events each contained zero rows. Real merchant authentication, two-merchant RLS isolation, checkout, webhook, receipt sharing, and payout-recipient tests have not been exercised.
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
- 2026-12-18: Added merchant transaction history and shareable receipts. Receipts are offered only for `authorized` or `settled` records, and the history is loaded through merchant-scoped RLS. A separate payout status is displayed alongside payment status.
- 2026-12-18: Added Paystack M-Pesa payout-recipient registration and a merchant destination list. The Edge Function requires an approved merchant, calls Paystack with the M-Pesa `mobile_money` recipient type, and stores only the recipient code plus a masked number. Added a per-merchant recipient uniqueness index and restricted authenticated clients to read-only access on payout destination records; all writes are server-side.
- 2026-12-18: Added a Deno CI workflow for all Supabase Edge Functions. The first run caught incorrect access to `userClaims.sub`; all authenticated functions now use the normalized `userClaims.id`. Re-deployed the affected functions. Deno check run #7 passed all Edge Functions.
- 2026-12-18: Added `provider_channel` to payment transactions so history and receipts show the actual Paystack channel separately from the `paystack_checkout` initiation method. Updated and redeployed verification and webhook functions.
- 2026-12-18: Android Build and Test run #93 passed all steps. Downloaded and ZIP-tested artifact `17206321575`; ZIP SHA-256 `d6afc26955740e9e5d62c2bb589271bf7703810baeb087840fda7b5f00624263`; APK SHA-256 `f4c0c81a4301f5ee35f560f1e1d786dfce8cca968b8307f5e7585d2fc62385ea`. The artifact expires 2026-12-25.
- 2026-12-18: Added `provider_channel` to payment records and receipts so the actual Paystack channel is preserved separately from the checkout method. The `record_paystack_provider_channel` migration is applied remotely and checked into GitHub.
- 2026-12-18: Hardened webhook refund handling to distinguish partial from full refunds, accumulate refund amounts from prior verified events, and flag missing refund amounts for reconciliation. The payment verification flow preserves partial-refund status. Customer email was removed from payment audit metadata; it is sent to Paystack for checkout but not persisted in transaction events. Deno CI run #9 passed all Edge Function type checks.
- 2026-12-18: Locked down payout destination reads: authenticated merchants can select only display-safe fields; the Paystack recipient token is server-only. Updated the duplicate-recipient recovery lookup to use the admin client, redeployed `create-payout-destination` v4, and verified zero Supabase security lints. Deno CI run #15 passed the updated Edge Function.
- 2026-12-18: Fixed two webhook/checkout races: checkout initialization now updates only `created` transactions so it cannot overwrite a fast webhook result; refund webhooks can update transactions even when delivered before charge-success, preventing later status downgrade. Deployed `initialize-pos-payment` v5 and `paystack-webhook` v9.
- 2026-12-18: Mapped recognized Paystack channels to the database's supported `payment_method` values while retaining the raw provider channel. Redeployed `verify-pos-payment` v9 and `paystack-webhook` v10; Deno CI run #17 passed.
- 2026-12-18: Added Compose instrumentation tests and an Android emulator CI job covering payment validation, KES minor-unit conversion, retryable verification failure, pending-receipt gating, authorized receipt sharing, and M-Pesa destination input. Android run #110 build/unit-test job passed; emulator test job is still running.
- 2026-12-18: Added `docs/OPERATIONS_RUNBOOK.md` with environment setup, secrets, webhook configuration, merchant approval, payment/refund operations, payout restrictions, data-security boundaries, and go-live checklist.

- 2026-12-18: Completed the RLS-scoped transaction-history repository, recent transaction UI, and shareable receipts for provider-authorized/settled payments. Added Paystack M-Pesa payout-recipient registration and saved-destination display; actual disbursements remain disabled pending business approval and transfer eligibility.
- 2026-12-18: Aligned the Android amount validator with the server's KES 1.00 minimum and added regression coverage. Confirmed the existing `20261218072653_paystack_event_contract` migration already includes `paystack_checkout`; removed a duplicate migration file. Remote migration history still needs baseline reconciliation, so no `db push` was run.
- 2026-12-18: Fixed payment audit inserts to match the live `transaction_events` schema and normalized Paystack channel values to the database's allowed payment-method enum. Redeployed initialize v3, verify v6, and webhook v4 successfully.
- 2026-12-18: Android Build and Test run #66 passed wrapper validation, all JVM tests, debug APK assembly, and artifact upload for commit `c9a3ea5`. Artifact: 14.5 MB, expires 2026-12-25. Physical-device, real-auth, and real-provider tests remain outstanding.

- 2026-12-18: Extended merchant transaction history to display payout status independently from payment status. Updated the README to describe the current hosted-checkout, receipt, and payout-destination scope without implying live money movement.
- 2026-12-18: Verified all six deployed Supabase Edge Function source files match the corresponding GitHub source. Current active versions: initialize v4, verify v8, webhook v8, return v1, onboarding v5, and payout destination v2. All report ACTIVE.
- 2026-12-18: Android Build and Test run #75 passed wrapper verification, all JVM unit tests, debug APK assembly, and artifact upload for commit `b5bb3d1`. Artifact is 14.5 MB and expires 2026-12-25.

- 2026-12-18: Inspected remote Supabase migration history and matched it to the repository. Confirmed only the initial schema and client-column privilege migrations are unrecorded remotely; the Paystack contract, payout-recipient uniqueness, and client-write restriction migrations are recorded. Removed the duplicate hosted-checkout migration; no database migration repair or push was performed.

- 2026-12-18: Added cumulative refund accounting from Paystack `refund.processed` events so partial refunds remain `partially_refunded` until the recorded total reaches the original payment amount. Unknown refund amounts are never labelled as fully refunded. Verification preserves partial-refund status, and duplicate amount-mismatch webhook retries are acknowledged idempotently. Supabase Deno Edge Function Checks run #11 passed.
- 2026-12-18: Removed customer email from payment audit metadata to minimize stored customer data; the email is sent only to Paystack for checkout initialization.
- 2026-12-18: Reconciled the live `provider_channel` column with source migrations. The remote database already recorded `20261218073702_record_paystack_provider_channel`; applied an idempotent follow-up migration `20261218074154_add_payment_provider_channel` and committed its matching file. The two original schema/privilege migrations remain unrecorded and still require safe baseline reconciliation.

- 2026-12-18: Android Build and Test run #95 passed all substantive steps for commit `ca7e83d`, including the partial-refund UI and payout-status history. Uploaded debug APK artifact (14.54 MB) expires 2026-12-25. Supabase Edge Function Checks run #11 also passed Deno type-checking for the cumulative-refund webhook changes.
