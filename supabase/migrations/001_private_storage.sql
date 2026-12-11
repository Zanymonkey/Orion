begin;
create table public.orion_private_records (
 user_id uuid not null references auth.users(id) on delete cascade default auth.uid(),
 category text not null check (category in ('portfolio','strategy','journal','watchlist','analysis','settings')),
 record_id uuid not null default gen_random_uuid(),
 payload jsonb not null check (jsonb_typeof(payload) = 'object'),
 updated_at timestamptz not null default now(),
 primary key (user_id, category, record_id)
);
alter table public.orion_private_records enable row level security;
alter table public.orion_private_records force row level security;
revoke all on public.orion_private_records from anon, authenticated;
grant select, insert, update, delete on public.orion_private_records to authenticated;
create policy own_read on public.orion_private_records for select to authenticated using (user_id = (select auth.uid()));
create policy own_insert on public.orion_private_records for insert to authenticated with check (user_id = (select auth.uid()));
create policy own_update on public.orion_private_records for update to authenticated using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()));
create policy own_delete on public.orion_private_records for delete to authenticated using (user_id = (select auth.uid()));
commit;
