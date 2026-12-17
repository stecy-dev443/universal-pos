-- Create a merchant profile automatically when a Supabase Auth user is created.
-- The business name is collected during sign-up and passed as Auth user metadata.
-- SECURITY DEFINER is limited to this insert; merchants still use RLS for normal access.

create or replace function public.handle_new_merchant_profile()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.merchant_profiles (
    user_id,
    business_name,
    contact_name,
    phone_number,
    country_code,
    default_currency
  )
  values (
    new.id,
    coalesce(nullif(trim(new.raw_user_meta_data ->> 'business_name'), ''), 'New business'),
    nullif(trim(new.raw_user_meta_data ->> 'contact_name'), ''),
    nullif(trim(new.raw_user_meta_data ->> 'phone_number'), ''),
    'KE',
    'KES'
  )
  on conflict (user_id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created_merchant_profile on auth.users;

create trigger on_auth_user_created_merchant_profile
  after insert on auth.users
  for each row execute function public.handle_new_merchant_profile();

comment on function public.handle_new_merchant_profile() is
  'Creates a minimal Kenya-first merchant profile from sign-up metadata. Does not grant clients elevated privileges.';
