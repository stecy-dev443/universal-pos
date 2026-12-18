-- Align the payment schema with Paystack hosted checkout and provider audit events.
alter table public.payment_transactions
  drop constraint if exists payment_transactions_payment_method_check;

alter table public.payment_transactions
  add constraint payment_transactions_payment_method_check
  check (payment_method in ('card', 'mpesa', 'airtel_money', 'qr', 'paystack_checkout'));

alter table public.transaction_events
  add column if not exists event_source text;

create unique index if not exists transaction_events_provider_event_unique
  on public.transaction_events (
    transaction_id,
    event_type,
    (metadata ->> 'provider_event_key')
  )
  where metadata ? 'provider_event_key';
