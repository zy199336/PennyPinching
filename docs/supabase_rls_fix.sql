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

drop policy if exists "Members can read their groups" on public.saving_groups;
drop policy if exists "Members can read group memberships" on public.group_members;

create policy "Members can read their groups"
on public.saving_groups
for select
to authenticated
using (public.is_group_member(id, auth.uid()));

create policy "Members can read group memberships"
on public.group_members
for select
to authenticated
using (
  user_id = auth.uid()
  or public.is_group_member(group_id, auth.uid())
);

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
where public.is_group_member(gm.group_id, auth.uid())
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
  and public.is_group_member(sg.id, auth.uid())
group by sg.id, sg.name, sg.collective_target_amount;
