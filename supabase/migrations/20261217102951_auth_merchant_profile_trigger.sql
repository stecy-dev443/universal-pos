-- Create a merchant profile automatically when an auth user is created.
-- Profile fields are convenience metadata only; never use user_metadata for authorization.

create or replace function public.handle_new_merchant_profile()
returns trigger
language plpgsql
security definer
set search_path = public
as $function$
begin
  insert into public.merchant_profiles (
    user_id, business_name, contact_name, phone_number, country_code, default_currency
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
$function$;

drop trigger if exists on_auth_user_created_merchant_profile on auth.users;
create trigger on_auth_user_created_merchant_profile
  after insert on auth.users
  for each row execute function public.handle_new_merchant_profile();
