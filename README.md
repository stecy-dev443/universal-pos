# Universal POS

A Kenya-first Android point-of-sale platform. The first release focuses on merchant access, a controlled merchant onboarding/approval flow, secure provider-hosted payment collection, transaction records, receipts, and merchant payouts.

## Product principles

- Keep the merchant flow simple: enter the item, amount, and customer email; the approved provider's hosted checkout presents the payment methods enabled for the merchant.
- Card credentials must be collected only by an acquirer-approved hosted component, SDK, or certified terminal. Universal POS must never receive or store PAN, CVV, PIN, track data, or raw card credentials.
- A payment authorization is not the same as settlement or payout. Display those states separately.
- Never show a successful payment unless confirmed by the payment provider's verified server-side response or webhook.
- Keep provider credentials on the server. Never ship secret/service-role keys in the Android app.
- Clearly label sandbox/test transactions; never represent a mock payment as real money.

## Current implementation

- Native Android app built with Kotlin, Jetpack Compose, and Material 3.
- Supabase Kotlin SDK 3.9.0 with email/password Auth, PKCE, persisted sessions, and the `universalpos://auth-callback` deep link.
- Merchant registration validates business/contact details and normalizes Kenyan mobile numbers to E.164.
- Merchant profile access is gated by server-controlled status: `incomplete`, `pending_review`, `approved`, or `suspended`.
- Merchants can update their own profile details. The deployed `submit-merchant-onboarding` Edge Function verifies the authenticated user and performs the one-way `incomplete` → `pending_review` transition using a server-only secret key.
- Paystack hosted-checkout integration creates server-side payment records, verifies provider status, validates signed webhooks, and returns customers to the Android app for status confirmation. No provider secret is stored in the app.
- Merchant transaction history is filtered by merchant identity and RLS; shareable text receipts are offered only for provider-authorized or settled transactions. Authorization, settlement, and payout status remain distinct.
- Merchants can register a Kenya M-Pesa payout destination through the server-side Paystack recipient API. The recipient remains pending until separately verified; the app sees only a masked number, while the provider recipient token stays server-side. This does not initiate a payout.
- Android CI runs wrapper verification, JVM unit tests, debug APK assembly, and artifact upload. A dependent Android emulator job runs Compose UI regression tests. A separate Deno workflow type-checks every Supabase Edge Function.

## Initial architecture

- Android merchant application.
- Supabase Auth and PostgreSQL for merchant identity and transaction records.
- Server-side payment and payout adapters. Paystack is the primary integration candidate, subject to merchant KYB, sandbox credentials, and confirmation of the required Kenya payment/payout rails.
- M-Pesa, Airtel Money, and bank payout destinations are modeled independently from the customer's payment method.

## Database foundation

The initial schema is in `supabase/migrations/20261217140000_initial_pos_schema.sql`. Follow-up migrations add the `paystack_checkout` pre-authorization method, provider webhook event source/idempotency, per-merchant payout recipient uniqueness, read-only merchant payout-destination access, and the actual Paystack provider channel. The remote migration history contains applied follow-up migrations for payment/webhook contracts, payout-recipient uniqueness, payout-destination column permissions, and provider-channel tracking. It still does not include the original schema and client-column-hardening migrations. Reconcile that drift before running `supabase db push`.

Tables:
- `merchant_profiles`
- `payout_destinations`
- `payment_transactions`
- `transaction_events`

All exposed tables have Row Level Security enabled. Merchants can read only their own records. Transaction status changes and merchant approval status are not writable by merchant clients; trusted server-side code owns those transitions.

## Operations

See the [Operations Runbook](docs/OPERATIONS_RUNBOOK.md) for environment setup, secrets, webhook configuration, merchant approval, payment/refund operations, payout restrictions, and go-live checks.

## Build and test

Requirements:
- JDK 17
- Android SDK Platform 37.0
- Android Build Tools 36.0.0
- Android Studio (recommended)

Run from the repository root:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

On Windows, use `gradlew.bat`.

## Supabase setup

- The Android app contains only the project's **publishable** Supabase key. It is expected to be public and relies on RLS for access control.
- Never add a Supabase secret key or Paystack secret key to the Android app or source-controlled client configuration.
- In Supabase Dashboard → Authentication → URL Configuration, add `universalpos://auth-callback` to the allowed redirect URLs. This is required for email-confirmation links to return to the Android app.
- The Edge Functions are deployed with gateway JWT verification disabled because the new publishable/secret API keys are not JWTs. Authenticated functions use `@supabase/server` middleware to validate the user's session; the webhook validates Paystack signatures itself.
- Configure these server-side Edge Function secrets in the Supabase project: `PAYSTACK_SECRET_KEY` and `PAYSTACK_WEBHOOK_SECRET` (plus `PAYSTACK_WEBHOOK_SECRET_PREVIOUS` only during signing-secret rotation). Never put them in Android BuildConfig or GitHub source.
- Configure the Paystack webhook URL as `https://xpixrdmarckbnnxxjvba.supabase.co/functions/v1/paystack-webhook` in the Paystack Dashboard. Enable the `charge.success` and `refund.processed` events. Test and live webhook signing secrets are separate.

## Not yet enabled

- Live payment acceptance (Paystack credentials, business KYB, and sandbox-to-production verification are not confirmed)
- Production Daraja M-Pesa STK Push and live M-Pesa / Airtel Money collections (the Daraja STK implementation is in the open review branch only; it has not been deployed or sandbox-tested yet)
- Card-present/NFC/SoftPOS acceptance and automated payout initiation/reconciliation (recipient registration is implemented; transfers remain disabled pending KYB/transfer eligibility and sandbox verification)
- Automatic settlement or merchant disbursements
- Full KYC document collection and an admin approval console
- Customer self-service purchase history
- Production release

These require provider approval, secure SDK integration, sandbox testing, compliance review, and end-to-end verification. The current debug APK is for development/device review only, not live payment acceptance. The latest Android CI build includes payment, transaction-history, receipt, and payout-destination UI; Deno type-checking passes for all Edge Functions. Compose emulator tests cover payment validation, retryable verification, receipt gating, and payout destination input. Real merchant login, physical-device tests, provider secrets, webhook delivery, and sandbox transactions are still outstanding.

### Daraja M-Pesa STK Push (review branch)

The review branch adds a server-side STK Push flow alongside the existing Paystack card checkout. Configure these Supabase Edge Function secrets only after confirming the shortcode is authorized for the Daraja app:

- `DARAJA_CONSUMER_KEY`
- `DARAJA_CONSUMER_SECRET`
- `DARAJA_SHORTCODE`
- `DARAJA_PASSKEY`
- `DARAJA_ENVIRONMENT` = `sandbox` for testing; do not switch to `production` before Safaricom approval and end-to-end verification.
- Optional `DARAJA_TRANSACTION_TYPE` = `CustomerPayBillOnline` for PayBill or `CustomerBuyGoodsOnline` for Till.

The callback endpoint is `https://xpixrdmarckbnnxxjvba.supabase.co/functions/v1/mpesa-stk-callback`. Register it with the relevant Daraja app if Safaricom requires callback URL registration for the product. The app only displays a successful payment after a callback or a Safaricom STK status query verifies the result. An accepted STK initiation response is not proof of payment.

**Collection routing:** this first implementation uses one platform-configured shortcode/passkey. It collects to that shortcode; it does not dynamically route each merchant to a separate PayBill/Till. Confirm the approved collection/settlement arrangement before production. Never place Daraja credentials in the Android app or source control.
