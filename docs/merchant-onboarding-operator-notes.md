# Merchant onboarding — operator verification notes

The Android onboarding form now presents safe messages for known HTTP responses and a generic retry message for unexpected transport/SDK failures. The form keeps its locally entered values after a failed request. The UI change does not establish that the production Supabase function or database policy is healthy.

## Items for an authorized Supabase project operator

1. **Confirm the deployed Edge Function.** Verify that `submit-merchant-onboarding` is deployed to the Universal POS Supabase project and that the deployed version matches `supabase/functions/submit-merchant-onboarding/index.ts`.
2. **Inspect function logs for a controlled test submission.** In particular, verify that the authenticated request has a user ID and that the admin update client is available. The function uses `context.supabaseAdmin`; confirm this property is provided by the deployed `@supabase/server` runtime and that it can update `merchant_profiles`.
3. **Verify database state and constraints.** Confirm the signed-in user's `merchant_profiles` row exists, is unique by `user_id`, and has the expected `incomplete` onboarding status before submission. Check required columns, enum/check constraints, and update triggers.
4. **Verify RLS and grants.** Confirm the authenticated user can update only their own business/contact/phone fields, and that the Edge Function's privileged update can transition only the intended row from `incomplete` to `pending_review`. Do not weaken RLS globally to make onboarding pass.
5. **Check the profile-details update.** The current Android `updateOwnDetails` call does not request or verify an affected-row count. A zero-row update could therefore be followed by a submission attempt using stale database values. Consider changing it to return the updated row and fail safely when no row is updated.
6. **Check the client configuration and session.** Confirm the app is using the intended Supabase project and that the user's access token is current when the function is invoked.

## What has and has not been verified

- Automated unit tests cover simulated HTTP status responses (401, 403, 404, 409, 422, 500, and an unexpected status) and ensure the displayed messages are generic/sanitized.
- The form's loading state, disabled submit action, local field retention, retry affordance, and success confirmation are implemented in the Compose screen.
- A live Supabase submission, deployed Edge Function health, database/RLS behavior, and a full Android UI/emulator run have **not** been verified as part of this change. The authorized operator should complete those checks before treating merchant onboarding as production-ready.

Never share raw function logs, access tokens, service-role credentials, or unredacted backend responses with customers.
