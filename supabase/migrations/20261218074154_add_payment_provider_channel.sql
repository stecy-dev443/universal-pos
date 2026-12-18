-- Idempotently ensure the provider-reported channel is available separately
-- from the normalized payment_method enum. The preceding migration introduced
-- this column; this follow-up repairs migration-history parity after a manual
-- schema reconciliation.
alter table public.payment_transactions
  add column if not exists provider_channel text;
