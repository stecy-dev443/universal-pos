-- Harden merchant-facing column privileges.
-- Merchants cannot approve themselves or set provider verification metadata.

revoke update on public.merchant_profiles from authenticated;
grant update (business_name, contact_name, phone_number, default_currency)
  on public.merchant_profiles to authenticated;
revoke insert on public.merchant_profiles from authenticated;
grant insert (user_id, business_name, contact_name, phone_number, country_code, default_currency)
  on public.merchant_profiles to authenticated;

revoke insert, update, delete on public.payout_destinations from authenticated;
grant insert (merchant_id, provider, display_name, currency)
  on public.payout_destinations to authenticated;
grant update (display_name, is_default)
  on public.payout_destinations to authenticated;
grant delete on public.payout_destinations to authenticated;

create index if not exists payment_transactions_payout_destination_id_idx
  on public.payment_transactions(payout_destination_id);
create index if not exists transaction_events_merchant_id_idx
  on public.transaction_events(merchant_id);
