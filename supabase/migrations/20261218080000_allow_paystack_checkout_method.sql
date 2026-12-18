-- Allow the provider-neutral hosted checkout method before the provider confirms
-- the actual rail (card, M-Pesa, Airtel Money, or another enabled channel).
-- The live project already has this constraint; keep fresh installs aligned.
alter table public.payment_transactions
  drop constraint if exists payment_transactions_payment_method_check;

alter table public.payment_transactions
  add constraint payment_transactions_payment_method_check
  check (payment_method in ('card', 'mpesa', 'airtel_money', 'qr', 'paystack_checkout'));
