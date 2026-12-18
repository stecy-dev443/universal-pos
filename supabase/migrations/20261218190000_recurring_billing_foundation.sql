-- Universal POS recurring billing foundation.
-- Provider tokens/references only; never store PAN, CVV, PIN, or raw card data.
create table if not exists public.billing_customers (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  customer_name text not null check (length(trim(customer_name)) between 2 and 120),
  email text,
  phone_number text,
  account_reference text not null,
  service_address text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint billing_customer_contact check (email is not null or phone_number is not null),
  constraint billing_customer_reference_nonempty check (length(trim(account_reference)) between 1 and 80),
  unique (merchant_id, account_reference),
  unique (id, merchant_id)
);

create table if not exists public.billing_plans (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  plan_name text not null check (length(trim(plan_name)) between 2 and 100),
  description text,
  currency text not null default 'KES' check (currency ~ '^[A-Z]{3}$'),
  amount_minor bigint not null check (amount_minor >= 100),
  frequency text not null check (frequency in ('DAILY','WEEKLY','MONTHLY','YEARLY')),
  billing_day smallint check (billing_day between 1 and 28),
  max_cycles integer check (max_cycles is null or max_cycles > 0),
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.billing_subscriptions (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  customer_id uuid not null,
  plan_id uuid not null,
  status text not null default 'pending_authorization'
    check (status in ('pending_authorization','active','paused','past_due','cancelled','completed','failed')),
  provider text not null default 'pesapal' check (provider in ('pesapal','flutterwave','manual')),
  provider_account_reference text not null,
  provider_tracking_id text,
  customer_consent_at timestamptz,
  consent_ip inet,
  consent_text_version text,
  starts_on date not null,
  ends_on date,
  next_billing_at timestamptz,
  last_billed_at timestamptz,
  cancelled_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  foreign key (customer_id, merchant_id) references public.billing_customers(id, merchant_id) on delete cascade,
  foreign key (plan_id) references public.billing_plans(id) on delete restrict,
  unique (provider, provider_account_reference),
  constraint subscription_end_after_start check (ends_on is null or ends_on >= starts_on)
);

create table if not exists public.billing_invoices (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  subscription_id uuid not null references public.billing_subscriptions(id) on delete cascade,
  customer_id uuid not null references public.billing_customers(id) on delete cascade,
  invoice_number text not null unique default ('UB-' || upper(substr(replace(gen_random_uuid()::text,'-',''),1,12))),
  description text not null,
  amount_minor bigint not null check (amount_minor >= 0),
  currency text not null default 'KES' check (currency ~ '^[A-Z]{3}$'),
  billing_period_start date not null,
  billing_period_end date not null,
  due_at timestamptz not null,
  status text not null default 'pending' check (status in ('pending','processing','paid','failed','void','overdue')),
  provider text,
  provider_tracking_id text,
  paid_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (subscription_id, billing_period_start, billing_period_end),
  constraint invoice_period_valid check (billing_period_end >= billing_period_start)
);

create table if not exists public.billing_events (
  id uuid primary key default gen_random_uuid(),
  merchant_id uuid not null references auth.users(id) on delete cascade,
  subscription_id uuid references public.billing_subscriptions(id) on delete set null,
  invoice_id uuid references public.billing_invoices(id) on delete set null,
  event_type text not null,
  message text,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists billing_customers_merchant_idx on public.billing_customers(merchant_id, created_at desc);
create index if not exists billing_plans_merchant_idx on public.billing_plans(merchant_id, is_active);
create index if not exists billing_subscriptions_due_idx on public.billing_subscriptions(status, next_billing_at) where status in ('active','past_due');
create index if not exists billing_invoices_merchant_idx on public.billing_invoices(merchant_id, due_at desc);
create index if not exists billing_events_subscription_idx on public.billing_events(subscription_id, created_at desc);

alter table public.billing_customers enable row level security;
alter table public.billing_plans enable row level security;
alter table public.billing_subscriptions enable row level security;
alter table public.billing_invoices enable row level security;
alter table public.billing_events enable row level security;

create policy "Merchants manage own billing customers" on public.billing_customers
  for all to authenticated using ((select auth.uid()) = merchant_id)
  with check ((select auth.uid()) = merchant_id);
create policy "Merchants manage own billing plans" on public.billing_plans
  for all to authenticated using ((select auth.uid()) = merchant_id)
  with check ((select auth.uid()) = merchant_id);
create policy "Merchants read own subscriptions" on public.billing_subscriptions
  for select to authenticated using ((select auth.uid()) = merchant_id);
create policy "Merchants read own invoices" on public.billing_invoices
  for select to authenticated using ((select auth.uid()) = merchant_id);
create policy "Merchants read own billing events" on public.billing_events
  for select to authenticated using ((select auth.uid()) = merchant_id);

revoke all on public.billing_customers from anon;
revoke all on public.billing_plans from anon;
revoke all on public.billing_subscriptions from anon;
revoke all on public.billing_invoices from anon;
revoke all on public.billing_events from anon;
grant select, insert, update, delete on public.billing_customers to authenticated;
grant select, insert, update, delete on public.billing_plans to authenticated;
grant select on public.billing_subscriptions, public.billing_invoices, public.billing_events to authenticated;

comment on table public.billing_subscriptions is
  'Customer-authorized recurring billing agreements. Provider owns card vaulting and recurring charge execution.';
comment on column public.billing_subscriptions.provider_account_reference is
  'Opaque merchant/customer billing reference sent to the provider; never a card number or security code.';
comment on table public.billing_invoices is
  'Recurring billing ledger. Variable-usage invoices are tracked separately from fixed recurring provider mandates.';
