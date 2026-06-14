# PennyPinching 安卓存钱 App 需求说明

## 目标

开发一个安卓 App：`PennyPinching`。

它和普通记账 App 一样支持日常收入、支出记录，但核心出发点不是“复盘花了多少钱”，而是“围绕存钱目标控制还能花多少钱”。用户进入 App 后先输入月收入，再选择自己的省钱人格形象，系统根据形象推荐每月存钱比例，并在后续记账中持续显示本月距离存钱目标还有多远、还能花多少钱、目标完成度如何。

App 需要支持单人存钱，也需要支持基于 Supabase 云端的小组联机存钱。小组可以选择“比赛模式”或“共同存钱模式”。

## 建议技术栈

- Android 原生 Kotlin。
- UI 使用 Jetpack Compose。
- 本地数据使用 Room 或 DataStore。
- 云端使用 Supabase PostgreSQL。
- 鉴权使用 Supabase Auth。
- 联机数据通过 Supabase 表和 Row Level Security 管理。
- 形象配图可以先使用本地占位图资源，后续替换为正式插画。

## 核心概念

### 月收入

用户首次进入 App 时必须输入月收入。

- 字段：`monthly_income`
- 类型：金额，保留 2 位小数
- 用途：计算推荐月存钱目标、月可花预算、完成度
- 后续允许用户在设置页修改

### 省钱形象

用户输入月收入后，需要选择一个省钱目标形象。

| 形象 | 推荐存钱比例 | 名称 | 描述 | 配图要求 |
| --- | ---: | --- | --- | --- |
| A | 20% | 零钱罐 | 象征性存一点钱，轻松起步，不给生活太大压力。 | 需要一张零钱罐或存钱罐风格插画 |
| B | 50% | 铁公鸡 | 精打细算，花钱前反复掂量，适合想认真控制预算的人。 | 需要一张铁公鸡风格插画 |
| C | 80% | 貔貅精 | 只进不出，极致吝啬，钱到了手里就别想出去。 | 需要一张貔貅精风格插画 |

计算规则：

```text
monthly_saving_target = monthly_income * saving_ratio
monthly_spending_budget = monthly_income - monthly_saving_target
```

其中：

- 零钱罐：`saving_ratio = 0.20`
- 铁公鸡：`saving_ratio = 0.50`
- 貔貅精：`saving_ratio = 0.80`

### 记账

用户可以记录日常交易。

交易类型：

- 支出
- 收入
- 存钱

建议字段：

- 金额
- 类型
- 分类
- 备注
- 日期时间
- 是否计入本月预算

支出会减少“本月还能花多少钱”。

存钱会增加“本月已存钱金额”。

额外收入可以选择：

- 计入本月收入，重新计算目标
- 不计入本月收入，只作为额外进账记录

### 首页展示

首页是核心操作界面，不做营销页。

必须显示：

- 当前省钱形象和名称
- 本月收入
- 推荐月存钱目标
- 本月已存钱金额
- 本月已支出金额
- 本月还能花多少钱
- 距离存钱目标还差多少钱
- 存钱完成度百分比
- 快速记一笔按钮
- 当前月份切换入口

计算规则：

```text
saved_amount = 本月存钱交易总额
spent_amount = 本月支出交易总额
remaining_to_save = max(monthly_saving_target - saved_amount, 0)
remaining_spending_budget = max(monthly_spending_budget - spent_amount, 0)
saving_progress = min(saved_amount / monthly_saving_target, 1.0)
```

当 `remaining_spending_budget <= 0` 时，首页需要明显提示用户本月预算已经用完。

当 `saving_progress >= 1.0` 时，首页需要显示目标达成状态，并触发奖励逻辑。

## 页面需求

### 1. 首次启动页

目标：完成基础配置。

流程：

1. 输入月收入。
2. 选择省钱形象。
3. 展示推荐月存钱金额和可花预算。
4. 点击“开始存钱”进入首页。

校验：

- 月收入必须大于 0。
- 必须选择一个形象。

### 2. 首页

目标：让用户一眼知道本月还能花多少、存钱进度如何。

首页模块：

- 顶部：当前月份、用户省钱形象。
- 预算卡片：本月还能花多少钱。
- 进度区：存钱目标完成度。
- 指标区：收入、目标、已存、已花、还差。
- 快捷操作：记支出、记存钱、记收入。
- 小组入口：显示当前小组状态，未加入时显示加入/创建入口。

### 3. 记一笔页

目标：快速记录交易。

字段：

- 类型：支出 / 收入 / 存钱
- 金额
- 分类
- 日期
- 备注

默认分类：

支出分类：

- 餐饮
- 交通
- 购物
- 娱乐
- 居住
- 医疗
- 学习
- 其他

收入分类：

- 工资
- 奖金
- 兼职
- 投资
- 其他

存钱分类：

- 固定存钱
- 临时存钱
- 小组目标
- 奖励后存钱

### 4. 明细页

目标：查看和管理交易记录。

功能：

- 按月份筛选。
- 按类型筛选。
- 展示交易列表。
- 支持编辑交易。
- 支持删除交易。

### 5. 奖励页

目标：让阶段性目标达成更有反馈。

奖励规则：

- 25% 进度：获得“小有节制”徽章。
- 50% 进度：获得“预算守门员”徽章。
- 75% 进度：获得“钱包防线专家”徽章。
- 100% 进度：获得“本月存钱达成”徽章。

奖励形式：

- 徽章
- 简短鼓励文案
- 可配置的小奖励建议

小奖励建议：

- 看一部电影
- 买一杯喜欢的饮品
- 吃一顿预算内的好饭
- 购买一个低价愿望清单物品
- 休息半天或安排一次轻量出行

注意：

- 奖励不应该破坏存钱目标。
- 奖励页需要提示用户：奖励预算建议来自剩余可花预算。

### 6. 小组页

目标：支持多人一起存钱。

小组模式：

#### 比赛模式

每个成员有自己的月收入、形象和存钱目标。

比较指标：

```text
member_progress = saved_amount / monthly_saving_target
```

排名按照完成度从高到低排列。

展示：

- 小组成员列表
- 每个人的完成度
- 排名
- 本月冠军

#### 共同存钱模式

小组设置一个共同目标金额。

所有成员存钱记录汇总到小组目标。

计算规则：

```text
group_saved_amount = 小组成员本月存钱交易总额
group_progress = min(group_saved_amount / group_target_amount, 1.0)
```

展示：

- 小组共同目标
- 已共同存入金额
- 小组完成度
- 成员贡献列表

### 7. 设置页

功能：

- 修改月收入。
- 修改省钱形象。
- 管理本地数据。
- 登录/退出 Supabase 账号。
- 查看当前小组。

修改月收入或省钱形象后，本月推荐目标需要重新计算。

## 本地数据模型建议

### UserProfile

```kotlin
data class UserProfile(
    val id: String,
    val monthlyIncome: Double,
    val savingPersona: SavingPersona,
    val createdAt: Long,
    val updatedAt: Long
)
```

### SavingPersona

```kotlin
enum class SavingPersona(
    val displayName: String,
    val ratio: Double,
    val description: String
) {
    COIN_JAR("零钱罐", 0.20, "象征性存一点钱，轻松起步，不给生活太大压力。"),
    IRON_ROOSTER("铁公鸡", 0.50, "精打细算，花钱前反复掂量，适合想认真控制预算的人。"),
    PIXIU("貔貅精", 0.80, "只进不出，极致吝啬，钱到了手里就别想出去。")
}
```

### Transaction

```kotlin
data class Transaction(
    val id: String,
    val type: TransactionType,
    val amount: Double,
    val category: String,
    val note: String?,
    val happenedAt: Long,
    val countInBudget: Boolean,
    val createdAt: Long,
    val updatedAt: Long
)
```

### TransactionType

```kotlin
enum class TransactionType {
    EXPENSE,
    INCOME,
    SAVING
}
```

## Supabase SQL

下面 SQL 用于 Supabase PostgreSQL。执行前先在 Supabase 项目中启用 Auth。所有业务表都开启 Row Level Security。

### 1. 枚举类型

```sql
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
```

### 2. 通用更新时间函数

```sql
create or replace function public.set_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;
```

### 3. 用户资料表

```sql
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
```

### 4. 交易表

```sql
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
```

### 5. 小组表

```sql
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
```

### 6. 小组成员表

```sql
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
```

### 7. 小组 RLS 策略

```sql
create policy "Members can read their groups"
on public.saving_groups
for select
to authenticated
using (
  exists (
    select 1
    from public.group_members gm
    where gm.group_id = saving_groups.id
      and gm.user_id = auth.uid()
  )
);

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
  or exists (
    select 1
    from public.group_members gm
    where gm.group_id = group_members.group_id
      and gm.user_id = auth.uid()
  )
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
```

### 8. 创建小组时自动添加 owner 成员

```sql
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
```

### 9. 小组排行榜视图

比赛模式使用此视图读取成员本月完成度。

```sql
create or replace view public.group_member_monthly_progress as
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
group by
  gm.group_id,
  gm.user_id,
  p.display_name,
  p.monthly_income,
  p.saving_persona;
```

### 10. 共同存钱模式视图

```sql
create or replace view public.group_collective_monthly_progress as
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
group by sg.id, sg.name, sg.collective_target_amount;
```

说明：

- Supabase 视图默认会按照调用者权限访问底层表。为了避免泄露非小组成员数据，客户端读取视图前仍应确保用户是该小组成员。
- 如果需要更严格控制，可改成 `security_invoker` 视图或 RPC 函数，并在函数内校验 `auth.uid()` 是否属于小组成员。

## Supabase 客户端功能

需要实现：

- 注册 / 登录 / 退出。
- 创建或更新 `profiles`。
- 同步交易到 `transactions`。
- 创建小组。
- 通过邀请码加入小组。
- 读取小组成员。
- 读取比赛排行榜。
- 读取共同存钱进度。

邀请码规则：

- 创建小组时生成 6 到 8 位随机大写字母和数字。
- 加入小组时通过 `saving_groups.invite_code` 查询目标小组。
- 查询到小组后插入 `group_members`。

## UI 风格要求

- 第一屏直接是 App 功能，不做宣传落地页。
- 页面风格应该轻量、清晰、偏记账工具，不要做成复杂营销页。
- 使用底部导航或清晰的顶部入口。
- 首页优先展示数字和进度。
- 省钱形象需要有插画或占位图。
- 按钮和输入框需要适合手机单手操作。
- 金额显示需要统一格式，例如 `¥3,200.00`。
- 进度显示使用进度条或环形进度组件。

## 形象图片资源建议

先在 Android 项目中准备以下资源名：

```text
res/drawable/persona_coin_jar.png
res/drawable/persona_iron_rooster.png
res/drawable/persona_pixiu.png
```

如果暂时没有正式图片，可以先使用占位图，但 UI 结构中必须保留图片位。

## 验收标准

### 基础流程

- 首次打开 App，可以输入月收入。
- 可以选择零钱罐、铁公鸡、貔貅精。
- 选择后能正确计算推荐每月存钱目标。
- 点击开始后进入首页。

### 计算正确性

当月收入为 `10000` 时：

- 零钱罐：目标存钱 `2000`，可花预算 `8000`。
- 铁公鸡：目标存钱 `5000`，可花预算 `5000`。
- 貔貅精：目标存钱 `8000`，可花预算 `2000`。

### 记账正确性

- 记录支出后，首页“本月还能花多少钱”减少。
- 记录存钱后，首页“已存钱金额”和“完成度”增加。
- 记录收入后，交易明细中可查看。
- 支持编辑和删除交易。

### 奖励功能

- 存钱完成度达到 25%、50%、75%、100% 时可以看到对应徽章。
- 100% 时显示本月存钱目标达成。

### 联机功能

- 用户可以登录。
- 用户可以创建小组。
- 用户可以通过邀请码加入小组。
- 比赛模式可以看到成员完成度排名。
- 共同存钱模式可以看到小组总进度和成员贡献。

### 数据安全

- 用户只能查看和修改自己的资料。
- 用户只能查看和修改自己的交易。
- 小组数据只对小组成员可见。
- 小组只有 owner 可以修改或删除。

## 非首版功能

以下功能不是第一版必须完成，但可以作为后续扩展：

- 预算分类上限。
- 周报/月报。
- 图表分析。
- 自动识别账单。
- 银行卡或支付平台导入。
- 小组聊天。
- 好友提醒。
- 自定义省钱形象。
- 自定义存钱比例。

## Codex Goal Mode 建议任务

可以将本文件作为 Goal Mode 输入，目标描述建议：

```text
请基于 PennyPinching_Goal_Mode.md 开发一个 Android Kotlin Jetpack Compose App。
优先完成可运行的本地单人版，包括首次启动配置、省钱形象选择、目标计算、首页、记账、明细、奖励页。
然后加入 Supabase 数据结构说明和联机小组功能接口。
如果当前目录没有 Android 项目，请创建一个新的 Android 项目骨架。
完成后请运行构建或测试，并说明如何启动。
```

