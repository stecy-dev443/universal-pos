alter table public.payment_transactions
  add column if not exists customer_name text,
  add column if not exists customer_phone text,
  add column if not exists transaction_location text;

alter table public.payment_transactions
  add constraint payment_transactions_customer_name_length
    check (customer_name is null or char_length(customer_name) between 2 and 100),
  add constraint payment_transactions_customer_phone_format
    check (customer_phone is null or customer_phone ~ '^254[17][0-9]{8}$'),
  add constraint payment_transactions_location_length
    check (transaction_location is null or char_length(transaction_location) between 1 and 160);
