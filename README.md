# Universal POS

A Kenya-first mobile point-of-sale platform. The initial product focuses on a simple merchant payment request, secure provider-hosted payment collection, transaction records, receipts, and merchant payouts.

## Product principles

- Keep the merchant flow simple: enter the item, amount, choose the payment method, and request payment.
- Card credentials must be collected only by an acquirer-approved hosted component, SDK, or certified terminal. Universal POS must never receive or store PAN, CVV, PIN, track data, or raw card credentials.
- A payment authorization is not the same as settlement or payout. Display those states separately.
- Never show a successful payment unless confirmed by the payment provider's verified server-side response or webhook.
- Keep provider credentials on the server. Never ship secret/service-role keys in the Android app.
- Clearly label sandbox/test transactions; never represent a mock payment as real money.

## Initial architecture

- Android merchant application (native Kotlin; implementation to follow).
- Supabase Auth and PostgreSQL for merchant identity and transaction records.
- Server-side payment and payout adapters (provider selection pending due diligence and written confirmation of supported keyed-card / SoftPOS flows and Kenya payout rails).
- M-Pesa, Airtel Money, bank payout destinations are modeled independently from the customer's payment method.

## Database foundation

The initial schema is in `supabase/migrations/20261217140000_initial_pos_schema.sql`.

Tables:
- `merchant_profiles`
- `payout_destinations`
- `payment_transactions`
- `transaction_events`

All exposed tables have Row Level Security enabled. Merchants can read only their own records. Transaction status changes are intentionally not writable by merchant clients; trusted server-side payment integration will own lifecycle updates.

## Local development

Android Studio and the Android SDK are required for the native app. Supabase project configuration will be supplied through local, uncommitted configuration; do not commit secrets.

## Not yet enabled

- Live card processing or card-present SoftPOS
- Live M-Pesa / Airtel Money collections or payouts
- Automatic settlement or merchant disbursements
- Production merchant onboarding / KYC
- Production release

These require provider approval, secure SDK integration, sandbox testing, compliance review, and end-to-end verification.
