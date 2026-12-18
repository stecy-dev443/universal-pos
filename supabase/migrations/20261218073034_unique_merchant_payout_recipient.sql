create unique index if not exists payout_destinations_merchant_recipient_unique
  on public.payout_destinations(merchant_id, provider_recipient_ref)
  where provider_recipient_ref is not null;
