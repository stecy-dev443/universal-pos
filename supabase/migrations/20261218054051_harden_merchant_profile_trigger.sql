-- Keep the auth trigger function private to the trigger execution path.
-- It must bypass merchant RLS to create the new user's profile, but must not be
-- callable as a public RPC by anon or authenticated clients.

create or replace function public.handle_new_merchant_profile()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
begin
  insert into public.merchant_profiles (
    user_id, business_name, contact_name, phone_number, country_code, default_currency
  )
  values (
    new.id,
    coalesce(nullif(pg_catalog.btrim(new.raw_user_meta_data ->> 'business_name'), ''), 'New business'),
    nullif(pg_catalog.btrim(new.raw_user_meta_data ->> 'contact_name'), ''),
    nullif(pg_catalog.btrim(new.raw_user_meta_data ->> 'phone_number'), ''),
    'KE',
    'KES'
  )
  on conflict (user_id) do nothing;
  return new;
end;
$function$;

revoke all on function public.handle_new_merchant_profile() from public, anon, authenticated;
