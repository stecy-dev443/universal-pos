revoke select on public.payout_destinations from authenticated;
grant select (
  id,
  merchant_id,
  provider,
  display_name,
  account_mask,
  currency,
  is_default,
  status,
  created_at,
  updated_at
) on public.payout_destinations to authenticated;
