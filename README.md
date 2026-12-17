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

Android Studio and the Android SDK are required for the native app.

1. Open the repository in Android Studio and allow Gradle to sync.
2. In the Supabase dashboard, open **Project Settings → API Keys** and copy the **publishable key** (or legacy anon key). Never use a secret or service-role key in the Android app.
3. In the project root, create or edit the uncommitted `local.properties` file and add:

   ```properties
   SUPABASE_URL=https://xpixrdmarckbnnxxjvba.supabase.co
   SUPABASE_PUBLISHABLE_KEY=sb_publishable_your_key_here
   ```

4. Sync Gradle and run the `app` configuration on an Android device or emulator.

The app reads these values into `BuildConfig`; `local.properties` is ignored by Git. If the publishable key is missing, the app displays a setup notice rather than pretending authentication is working.

## Merchant authentication milestone

- Email/password registration, sign-in, sign-out and password-reset request screens are implemented.
- Registration collects business name, contact name and phone number.
- The migration `supabase/migrations/20261217160000_auth_merchant_profile_trigger.sql` creates the merchant profile from sign-up metadata.
- Supabase Auth persists the session on the device; the app waits for session initialization before deciding whether to show login or the merchant home screen.
- Email verification must be enabled in Supabase Auth. After registration, the merchant checks their inbox and signs in after confirming the address.

The Android build is checked by GitHub Actions. Do not treat the milestone as device-tested until the CI build passes and the app has been installed and exercised on a real device or emulator.

## Not yet enabled

- Live card processing or card-present SoftPOS
- Live M-Pesa / Airtel Money collections or payouts
- Automatic settlement or merchant disbursements
- Production merchant onboarding / KYC
- Production release

These require provider approval, secure SDK integration, sandbox testing, compliance review, and end-to-end verification.
