-- Universal POS initial schema
-- Never store PAN, CVV, PIN, magnetic-stripe data, or raw card credentials.

create extension if not exists pgcrypto;

create table if not exists public.merchant_profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  business_name text not null,
  contact_name text,
  phone_number text,
  country_code text not null default 'KE',
  default_currency text not null default 'KES' check (default_currency ~ '^[A-Z]{3}$'),
  onboarding_status text not null default 'incomplete'
    check (onboarding_status in ('incomplete','pending_review','approved','suspended')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.payout_destinations (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  provider text not null check (provider in ('mpesa','airtel_money','bank')),
  display_name text not null,
  account_mask text,
  provider_recipient_ref text,
  currency text not null default 'KES' check (currency ~ '^[A-Z]{3}$'),
  is_default boolean not null default false,
  status text not null default 'pending'
    check (status in ('pending','verified','disabled','rejected')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint payout_display_name_nonempty check (length(trim(display_name)) > 0)
);

create unique index if not exists payout_one_default_per_merchant
  on public.payout_destinations(merchant_id) where is_default = true;

create table if not exists public.payment_transactions (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete restrict,
  item_description text not null,
  amount_minor bigint not null check (amount_minor > 0),
  currency text not null default 'KES' check (currency ~ '^[A-Z]{3}$'),
  payment_method text not null check (payment_method in ('card','mpesa','airtel_money','qr')),
  provider text,
  provider_transaction_ref text,
  status text not null default 'created'
    check (status in ('created','requires_action','processing','authorized','settled','failed','cancelled','refunded','partially_refunded')),
  card_brand text,
  card_last4 char(4) check (card_last4 is null or card_last4 ~ '^[0-9]{4}$'),
  payout_status text not null default 'not_started'
    check (payout_status in ('not_started','queued','processing','paid','failed','reversed')),
  payout_destination_id uuid references public.payout_destinations(id) on delete set null,
  receipt_reference text not null unique default ('UP-' || upper(substr(replace(gen_random_uuid()::text,'-',''),1,12))),
  failure_code text,
  failure_message text,
  authorized_at timestamptz,
  settled_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint item_description_nonempty check (length(trim(item_description)) > 0)
);

create index if not exists payment_transactions_merchant_created
  on public.payment_transactions(merchant_id, created_at desc);

create index if not exists payment_transactions_provider_ref
  on public.payment_transactions(provider, provider_transaction_ref)
  where provider_transaction_ref is not null;

create table if not exists public.transaction_events (
  id uuid primary key default gen_random_uuid(),
  transaction_id uuid not null references public.payment_transactions(id) on delete cascade,
  merchant_id uuid not null references auth.users(id) on delete cascade,
  event_type text not null,
  event_message text,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists transaction_events_transaction_created
  on public.transaction_events(transaction_id, created_at);

alter table public.merchant_profiles enable row level security;
alter table public.payout_destinations enable row level security;
alter table public.payment_transactions enable row level security;
alter table public.transaction_events enable row level security;

create policy "Merchants read own profile" on public.merchant_profiles
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "Merchants create own profile" on public.merchant_profiles
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "Merchants update own profile" on public.merchant_profiles
  for update to authenticated using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create policy "Merchants read own payout destinations" on public.payout_destinations
  for select to authenticated using ((select auth.uid()) = merchant_id);
create policy "Merchants create own payout destinations" on public.payout_destinations
  for insert to authenticated with check ((select auth.uid()) = merchant_id);
create policy "Merchants update own payout destinations" on public.payout_destinations
  for update to authenticated using ((select auth.uid()) = merchant_id)
  with check ((select auth.uid()) = merchant_id);
create policy "Merchants delete own payout destinations" on public.payout_destinations
  for delete to authenticated using ((select auth.uid()) = merchant_id);

create policy "Merchants read own transactions" on public.payment_transactions
  for select to authenticated using ((select auth.uid()) = merchant_id);
create policy "Merchants read own transaction events" on public.transaction_events
  for select to authenticated using ((select auth.uid()) = merchant_id);

revoke all on public.merchant_profiles from anon;
revoke all on public.payout_destinations from anon;
revoke all on public.payment_transactions from anon;
revoke all on public.transaction_events from anon;

grant select, insert, update on public.merchant_profiles to authenticated;
grant select, insert, update, delete on public.payout_destinations to authenticated;
grant select on public.payment_transactions to authenticated;
grant select on public.transaction_events to authenticated;

comment on table public.payment_transactions is
  'Payment lifecycle records only. Never store PAN, CVV, PIN, track data, or raw card credentials.';
comment on column public.payout_destinations.provider_recipient_ref is
  'Opaque recipient token/reference issued by an approved payout provider; never store provider secrets or full account credentials.';
