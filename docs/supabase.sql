create extension if not exists pgcrypto;

create type public.saving_persona as enum (
  'coin_jar',
  'iron_rooster',
  'pixiu'
);

create type public.transaction_type as enum (
  'expense',
  'income',
  'saving'
);

create type public.group_mode as enum (
  'competition',
  'collective'
);

create type public.group_role as enum (
  'owner',
  'member'
);

create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

create table public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  display_name text,
  monthly_income numeric(12, 2) not null check (monthly_income > 0),
  saving_persona public.saving_persona not null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create trigger profiles_set_updated_at
before update on public.profiles
for each row execute function public.set_updated_at();

alter table public.profiles enable row level security;

create policy "Users can read own profile"
on public.profiles
for select
to authenticated
using (auth.uid() = id);

create policy "Users can insert own profile"
on public.profiles
for insert
to authenticated
with check (auth.uid() = id);

create policy "Users can update own profile"
on public.profiles
for update
to authenticated
using (auth.uid() = id)
with check (auth.uid() = id);

create table public.transactions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  type public.transaction_type not null,
  amount numeric(12, 2) not null check (amount > 0),
  category text not null,
  note text,
  happened_at timestamptz not null default now(),
  count_in_budget boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index transactions_user_happened_at_idx
on public.transactions (user_id, happened_at desc);

create trigger transactions_set_updated_at
before update on public.transactions
for each row execute function public.set_updated_at();

alter table public.transactions enable row level security;

create policy "Users can read own transactions"
on public.transactions
for select
to authenticated
using (auth.uid() = user_id);

create policy "Users can insert own transactions"
on public.transactions
for insert
to authenticated
with check (auth.uid() = user_id);

create policy "Users can update own transactions"
on public.transactions
for update
to authenticated
using (auth.uid() = user_id)
with check (auth.uid() = user_id);

create policy "Users can delete own transactions"
on public.transactions
for delete
to authenticated
using (auth.uid() = user_id);

create table public.saving_groups (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  mode public.group_mode not null,
  owner_id uuid not null references auth.users(id) on delete cascade,
  collective_target_amount numeric(12, 2) check (collective_target_amount is null or collective_target_amount > 0),
  invite_code text not null unique,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index saving_groups_owner_idx
on public.saving_groups (owner_id);

create trigger saving_groups_set_updated_at
before update on public.saving_groups
for each row execute function public.set_updated_at();

alter table public.saving_groups enable row level security;

create table public.group_members (
  group_id uuid not null references public.saving_groups(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role public.group_role not null default 'member',
  joined_at timestamptz not null default now(),
  primary key (group_id, user_id)
);

create index group_members_user_idx
on public.group_members (user_id);

alter table public.group_members enable row level security;

create or replace function public.is_group_member(target_group_id uuid, target_user_id uuid)
returns boolean
language sql
security definer
set search_path = public
set row_security = off
as $$
  select exists (
    select 1
    from public.group_members
    where group_id = target_group_id
      and user_id = target_user_id
  );
$$;

create policy "Members can read their groups"
on public.saving_groups
for select
to authenticated
using (public.is_group_member(id, auth.uid()));

create policy "Users can create owned groups"
on public.saving_groups
for insert
to authenticated
with check (auth.uid() = owner_id);

create policy "Owners can update groups"
on public.saving_groups
for update
to authenticated
using (auth.uid() = owner_id)
with check (auth.uid() = owner_id);

create policy "Owners can delete groups"
on public.saving_groups
for delete
to authenticated
using (auth.uid() = owner_id);

create policy "Members can read group memberships"
on public.group_members
for select
to authenticated
using (
  user_id = auth.uid()
  or public.is_group_member(group_id, auth.uid())
);

create policy "Users can join groups as themselves"
on public.group_members
for insert
to authenticated
with check (auth.uid() = user_id);

create policy "Users can leave groups"
on public.group_members
for delete
to authenticated
using (auth.uid() = user_id);

create or replace function public.add_group_owner_as_member()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.group_members (group_id, user_id, role)
  values (new.id, new.owner_id, 'owner');
  return new;
end;
$$;

create trigger saving_groups_add_owner_member
after insert on public.saving_groups
for each row execute function public.add_group_owner_as_member();

create or replace function public.join_group_by_invite(target_invite_code text)
returns setof public.saving_groups
language plpgsql
security definer
set search_path = public
set row_security = off
as $$
declare
  target_group_id uuid;
begin
  select id
  into target_group_id
  from public.saving_groups
  where invite_code = upper(trim(target_invite_code));

  if target_group_id is null then
    raise exception 'Invalid invite code';
  end if;

  insert into public.group_members (group_id, user_id, role)
  values (target_group_id, auth.uid(), 'member')
  on conflict (group_id, user_id) do nothing;

  return query
  select *
  from public.saving_groups
  where id = target_group_id;
end;
$$;

create or replace function public.create_saving_group(
  group_name text,
  group_mode public.group_mode,
  target_amount numeric default null
)
returns setof public.saving_groups
language plpgsql
security definer
set search_path = public
set row_security = off
as $$
declare
  new_group_id uuid;
  generated_invite_code text;
begin
  if auth.uid() is null then
    raise exception 'Not authenticated';
  end if;

  if group_mode = 'collective' and (target_amount is null or target_amount <= 0) then
    raise exception 'Collective target amount must be greater than 0';
  end if;

  loop
    generated_invite_code := 'PX' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 6));
    exit when not exists (
      select 1
      from public.saving_groups
      where invite_code = generated_invite_code
    );
  end loop;

  insert into public.saving_groups (
    name,
    mode,
    owner_id,
    collective_target_amount,
    invite_code
  )
  values (
    coalesce(nullif(trim(group_name), ''), '我的存钱小组'),
    group_mode,
    auth.uid(),
    case when group_mode = 'collective' then target_amount else null end,
    generated_invite_code
  )
  returning id into new_group_id;

  return query
  select *
  from public.saving_groups
  where id = new_group_id;
end;
$$;

create or replace view public.group_member_monthly_progress
with (security_invoker = true)
as
select
  gm.group_id,
  gm.user_id,
  p.display_name,
  p.monthly_income,
  p.saving_persona,
  case p.saving_persona
    when 'coin_jar' then 0.20
    when 'iron_rooster' then 0.50
    when 'pixiu' then 0.80
  end as saving_ratio,
  p.monthly_income *
    case p.saving_persona
      when 'coin_jar' then 0.20
      when 'iron_rooster' then 0.50
      when 'pixiu' then 0.80
    end as monthly_saving_target,
  coalesce(sum(t.amount) filter (
    where t.type = 'saving'
      and date_trunc('month', t.happened_at) = date_trunc('month', now())
  ), 0) as saved_amount,
  least(
    coalesce(sum(t.amount) filter (
      where t.type = 'saving'
        and date_trunc('month', t.happened_at) = date_trunc('month', now())
    ), 0)
    /
    nullif(
      p.monthly_income *
      case p.saving_persona
        when 'coin_jar' then 0.20
        when 'iron_rooster' then 0.50
        when 'pixiu' then 0.80
      end,
      0
    ),
    1.0
  ) as progress
from public.group_members gm
join public.profiles p on p.id = gm.user_id
left join public.transactions t on t.user_id = gm.user_id
where exists (
  select 1
  from public.group_members viewer
  where viewer.group_id = gm.group_id
    and viewer.user_id = auth.uid()
)
group by
  gm.group_id,
  gm.user_id,
  p.display_name,
  p.monthly_income,
  p.saving_persona;

create or replace view public.group_collective_monthly_progress
with (security_invoker = true)
as
select
  sg.id as group_id,
  sg.name,
  sg.collective_target_amount,
  coalesce(sum(t.amount) filter (
    where t.type = 'saving'
      and date_trunc('month', t.happened_at) = date_trunc('month', now())
  ), 0) as group_saved_amount,
  least(
    coalesce(sum(t.amount) filter (
      where t.type = 'saving'
        and date_trunc('month', t.happened_at) = date_trunc('month', now())
    ), 0)
    / nullif(sg.collective_target_amount, 0),
    1.0
  ) as group_progress
from public.saving_groups sg
join public.group_members gm on gm.group_id = sg.id
left join public.transactions t on t.user_id = gm.user_id
where sg.mode = 'collective'
  and exists (
    select 1
    from public.group_members viewer
    where viewer.group_id = sg.id
      and viewer.user_id = auth.uid()
  )
group by sg.id, sg.name, sg.collective_target_amount;
