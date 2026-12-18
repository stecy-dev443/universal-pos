# Merchant login location audit — operator notes

## Behaviour
- The sign-in screen offers an unchecked, optional consent checkbox.
- Android requests only `ACCESS_COARSE_LOCATION`, and only after the merchant opts in and taps Sign in.
- No fine or background location permission is requested.
- A recent network/passive last-known location is used only if it is no older than ten minutes.
- Coordinates are rounded to two decimal places before storage.
- Every successful sign-in attempts to create a row in `merchant_login_activity`. If the merchant declines, coordinates are null and `location_source` is `not_shared`. If permission is granted but no recent location is available, the row records `unavailable`.
- A failed audit insert never blocks sign-in.
- The record is device-reported and must not be treated as proof of physical presence or used as the sole fraud signal.

## Required production rollout
1. Confirm the correct Universal POS Supabase project is selected (`xpixrdmarckbnnxxjvba`).
2. Apply `supabase/migrations/20261218100000_add_merchant_login_activity.sql`.
3. Confirm the table is exposed through the Data API if required by project settings.
4. Verify RLS is enabled and that an authenticated merchant can insert and read only rows where `user_id = auth.uid()`.
5. Test a successful login with the consent box unchecked, with consent granted, and with permission denied. Login must succeed in all three cases.
6. Confirm that denied/not-shared cases persist no coordinates, and that granted cases store rounded coordinates only.
7. Review retention and access to login activity before exposing a login-history screen to merchants or staff.

## Connection status
The currently connected Supabase account does not list project `xpixrdmarckbnnxxjvba`; therefore this migration has been committed to the repository but has not been applied to the live database.
