revoke all on public.payout_destinations from authenticated;
grant select on public.payout_destinations to authenticated;

drop policy if exists "Merchants create own payout destinations" on public.payout_destinations;
drop policy if exists "Merchants update own payout destinations" on public.payout_destinations;
drop policy if exists "Merchants delete own payout destinations" on public.payout_destinations;
