-- Optional, consent-based login location context for merchant security history.
-- Coordinates are rounded by the Android client and are device-reported, not verified.

create table if not exists public.merchant_login_activity (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  location_consent boolean not null default false,
  latitude numeric(5,2),
  longitude numeric(5,2),
  accuracy_meters real,
  location_source text not null default 'not_shared'
    check (location_source in ('android_approximate', 'not_shared', 'unavailable')),
  created_at timestamptz not null default now(),
  constraint merchant_login_latitude_range
    check (latitude is null or latitude between -90 and 90),
  constraint merchant_login_longitude_range
    check (longitude is null or longitude between -180 and 180),
  constraint merchant_login_location_pair
    check ((latitude is null) = (longitude is null)),
  constraint merchant_login_accuracy_nonnegative
    check (accuracy_meters is null or accuracy_meters >= 0),
  constraint merchant_login_consent_consistency
    check (
      (location_consent = false and latitude is null and longitude is null and location_source = 'not_shared')
      or
      (location_consent = true and location_source = 'android_approximate' and latitude is not null and longitude is not null)
      or
      (location_consent = true and location_source = 'unavailable' and latitude is null and longitude is null)
    )
);

create index if not exists merchant_login_activity_user_created
  on public.merchant_login_activity(user_id, created_at desc);

alter table public.merchant_login_activity enable row level security;

create policy "Merchants record own login activity"
  on public.merchant_login_activity
  for insert to authenticated
  with check ((select auth.uid()) = user_id);

create policy "Merchants read own login activity"
  on public.merchant_login_activity
  for select to authenticated
  using ((select auth.uid()) = user_id);

revoke all on public.merchant_login_activity from anon;
grant select, insert on public.merchant_login_activity to authenticated;

comment on table public.merchant_login_activity is
  'Successful merchant sign-ins. Location is optional, consent-based, approximate, and device-reported.';
comment on column public.merchant_login_activity.latitude is
  'Rounded approximate device latitude; not verified proof of physical presence.';
comment on column public.merchant_login_activity.longitude is
  'Rounded approximate device longitude; not verified proof of physical presence.';
