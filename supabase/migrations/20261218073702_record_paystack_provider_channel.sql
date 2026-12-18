alter table public.payment_transactions
  add column if not exists provider_channel text;
