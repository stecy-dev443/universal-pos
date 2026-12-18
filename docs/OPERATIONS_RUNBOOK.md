# Universal POS — Operations Runbook

## Release boundary

Universal POS currently provides a native Android merchant app, Supabase authentication/onboarding, Paystack hosted checkout, provider-side payment verification, signed webhook processing, transaction history, shareable receipts, and M-Pesa payout-recipient registration.

**It is not approved for live-money operations yet.** Do not advertise live payment acceptance, native M-Pesa STK push, card-present/NFC acceptance, or merchant disbursements. The app uses Paystack-hosted checkout; the customer completes payment on the provider page.

## Environments and secrets

Supabase project:
- Project ref: `xpixrdmarckbnnxxjvba`
- URL: `https://xpixrdmarckbnnxxjvba.supabase.co`
- Edge Function base: `https://xpixrdmarckbnnxxjvba.supabase.co/functions/v1`

Set these values in **Supabase Dashboard → Edge Functions → Secrets**. Use test credentials first and keep production credentials separate.

| Secret | Purpose |
|---|---|
| `PAYSTACK_SECRET_KEY` | Server-side checkout initialization, payment verification, and M-Pesa recipient registration |
| `PAYSTACK_WEBHOOK_SECRET` | Current timestamped Paystack webhook signature verification |
| `PAYSTACK_WEBHOOK_SECRET_PREVIOUS` | Optional previous signing secret during a controlled webhook-secret rotation |

Never add any of these values to Android BuildConfig, GitHub, logs, receipts, or client-side code. The Android app uses only the Supabase publishable key.

## Paystack dashboard configuration

1. Complete Paystack business KYB and confirm Kenya payment and transfer eligibility.
2. Start with test keys and test-mode transactions.
3. Set the webhook URL to:

   `https://xpixrdmarckbnnxxjvba.supabase.co/functions/v1/paystack-webhook`

4. Enable `charge.success` and `refund.processed`.
5. Configure the webhook signing secret in Supabase as `PAYSTACK_WEBHOOK_SECRET`.
6. Keep test and live keys/secrets separate. Do not switch to live until the sandbox checklist below passes and the platform account is approved.

The webhook validates the current timestamped HMAC-SHA512 signature and retains legacy `X-Paystack-Signature` validation for migration compatibility. Do not disable signature validation.

## Supabase Auth configuration

In **Supabase Dashboard → Authentication → URL Configuration**, add:

`universalpos://auth-callback`

to the allowed redirect URLs. Email-confirmation and real merchant sign-in must be tested on an Android device before onboarding is considered operational.

## Merchant onboarding and approval

Merchant statuses:
- `incomplete`: merchant has not submitted the required profile.
- `pending_review`: profile submitted; payment collection is blocked.
- `approved`: payment collection can be initialized.
- `suspended`: payment collection is blocked.

The app has no built-in admin review console yet. Until that is delivered, an authorized operator must review the merchant outside the app and approve the record through a trusted Supabase administrative workflow. Never approve a merchant solely to bypass testing. Keep an approval record outside the merchant-controlled client.

## Payment operations

Active Edge Functions:
- `initialize-pos-payment`
- `verify-pos-payment`
- `paystack-return`
- `paystack-webhook`
- `submit-merchant-onboarding`
- `create-payout-destination`

Expected collection flow:
1. Merchant must be `approved`.
2. Android validates item description, KES amount, and customer email.
3. `initialize-pos-payment` creates a server-side transaction and Paystack hosted-checkout URL.
4. Customer completes checkout on Paystack.
5. Android returns to Universal POS and calls `verify-pos-payment`.
6. The signed webhook independently updates payment/refund status and records idempotent audit events.
7. Only a server-confirmed `authorized` or `settled` transaction may produce a shareable receipt. A pending/processing payment is not a successful sale.

Payment status and payout status are separate. `authorized` is not the same as `settled`; neither means the merchant has received a payout.

## Refunds and reconciliation

- Paystack `refund.processed` webhooks drive full/partial refund status.
- Partial refunds remain `partially_refunded` until the verified cumulative refund amount reaches the original amount.
- Missing or inconsistent refund amounts must be manually reconciled; do not infer a full refund.
- Duplicate webhook event keys are protected by a database unique index.
- If a payment appears inconsistent, compare the Paystack transaction/refund record with the Universal POS transaction and its `transaction_events`. Do not edit a payment to `authorized`, `settled`, or `refunded` merely to make the UI look correct.

## Payout destinations

The app can register a Kenya M-Pesa recipient through Paystack. The destination remains `pending` until separately verified. The server stores Paystack's recipient token; the merchant client can read only display-safe fields and a masked phone number.

**No transfer/payout initiation function is enabled.** Do not mark a destination verified or a payout paid without provider evidence. Payouts require approved platform KYB, transfer eligibility, a verified destination, a controlled approval/reconciliation workflow, and sandbox proof.

## Data and security boundaries

- Never collect or store PAN, CVV, PIN, track data, or raw card credentials.
- Customer email is sent to Paystack for checkout but is not persisted in transaction audit metadata.
- The raw M-Pesa number is forwarded server-side to Paystack; Universal POS stores only the provider token and a masked number.
- Merchant client access is RLS-scoped. Payment lifecycle fields, event writes, payout-recipient tokens, and payout-destination writes are server-only.
- Supabase security advisor currently reports zero security lints.
- Do not run `supabase db push` until the remote migration history is reconciled with the original schema and client-column-hardening migrations. The later payment/payout migrations are already applied remotely and checked into the repository.

## Build and verification

Local/CI commands:

```bash
./gradlew --no-daemon testDebugUnitTest
./gradlew --no-daemon assembleDebug
./gradlew --no-daemon connectedDebugAndroidTest
```

CI:
- Android Build and Test: wrapper verification, JVM tests, APK build, artifact upload, and Android emulator Compose UI tests.
- Supabase Edge Function Checks: `deno check` across every function entry point.

Debug APKs are for development/device review only. A signed release build, release keystore management, privacy/PCI-scope review, Kenya regulatory review, real-device validation, real merchant authentication, two-merchant RLS isolation, and end-to-end provider sandbox proof remain release gates.

## Go-live checklist

- [ ] Platform Paystack KYB and Kenya payment/transfer eligibility confirmed.
- [ ] Test and live Paystack secrets installed in Supabase; no secrets committed.
- [ ] Paystack webhook URL and signing secret configured and verified.
- [ ] Supabase Auth redirect allowlist configured and email confirmation tested on Android.
- [ ] Trusted admin approval workflow available and tested.
- [ ] Two-merchant RLS isolation tests pass.
- [ ] Sandbox payment, duplicate/out-of-order webhook, partial/full refund, and reconciliation tests pass.
- [ ] M-Pesa recipient verification and payout workflow tested before any transfer feature is enabled.
- [ ] Real-device accessibility, offline/network recovery, and regression tests pass.
- [ ] Migration history safely reconciled.
- [ ] Signed release build, support runbook, incident process, and compliance approval complete.
