-- Fit / 练迹 云端数据结构 v1（2026-11-25）
-- 用法：在 Supabase 后台 SQL Editor 新建查询，整段粘贴后点 Run。
-- 可以重复执行：已存在的表会跳过，函数、触发器和权限规则会被替换成这里的版本。
-- 设计说明见 docs/superpowers/specs/2026-11-25-account-sync-design.md。

-- ---------------------------------------------------------------------------
-- 1. 公共函数
-- ---------------------------------------------------------------------------

-- 服务器在每次写入时记下时间，客户端据此增量拉取（server_updated_at > 上次拉取位置）。
-- 同时防止旧数据覆盖新数据：设备上传的 client_modified_at 比云端的旧，就保留云端这行。
create or replace function public.touch_server_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if tg_op = 'UPDATE' and new.client_modified_at < old.client_modified_at then
    return old;
  end if;
  new.server_updated_at := now();
  return new;
end;
$$;

-- 子表的行只能挂在自己的父行下面。
-- 外键检查不受行级权限约束，所以单靠外键，知道别人行 id 的人就能把数据挂到别人的训练下。
-- 这个函数以调用者的身份执行：别人的父行在行级权限下看不到，检查就不会通过。
create or replace function public.check_same_owner()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  if tg_table_name = 'sets' then
    if not exists (select 1 from public.sessions s where s.id = new.session_id and s.user_id = new.user_id)
       or not exists (select 1 from public.exercises e where e.id = new.exercise_id and e.user_id = new.user_id) then
      raise exception 'set % refers to a session or exercise that is not yours', new.id;
    end if;
  elsif tg_table_name = 'plan_items' then
    if not exists (select 1 from public.plans p where p.id = new.plan_id and p.user_id = new.user_id)
       or not exists (select 1 from public.exercises e where e.id = new.exercise_id and e.user_id = new.user_id) then
      raise exception 'plan item % refers to a plan or exercise that is not yours', new.id;
    end if;
  elsif tg_table_name = 'sessions' and new.plan_id is not null then
    if not exists (select 1 from public.plans p where p.id = new.plan_id and p.user_id = new.user_id) then
      raise exception 'session % refers to a plan that is not yours', new.id;
    end if;
  end if;
  return new;
end;
$$;

-- ---------------------------------------------------------------------------
-- 2. 表
-- 公共列：
--   id                 客户端生成的 UUID（body_logs、profiles 除外）
--   user_id            默认为当前登录用户
--   client_modified_at 设备上的修改时间（毫秒时间戳），用来判断冲突
--   server_updated_at  服务器写入时间，由触发器填写
--   deleted            删除标记，删除时改成 true，这样其他设备也能同步到这次删除
-- ---------------------------------------------------------------------------

-- Fit 动作
create table if not exists public.exercises (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  name text not null check (char_length(name) between 1 and 80),
  type text not null check (type in ('WEIGHT', 'TIMED', 'CARDIO')),
  cardio_fixed_dimension text check (cardio_fixed_dimension in ('DISTANCE', 'TIME')),
  fixed_value integer check (fixed_value > 0),
  level integer,
  distance_display_km boolean not null default false,
  weight_increment_kg double precision not null default 2.5 check (weight_increment_kg > 0),
  library_id text,
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 训练计划（Fit 的 workouts）
create table if not exists public.plans (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  name text not null check (char_length(name) between 1 and 80),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 计划里的动作（Fit 的 workout_exercises）
create table if not exists public.plan_items (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  plan_id uuid not null references public.plans (id) on delete cascade,
  exercise_id uuid not null references public.exercises (id) on delete cascade,
  sort_order integer not null default 0,
  target_sets integer not null check (target_sets between 1 and 50),
  target_reps integer check (target_reps between 1 and 200),
  target_weight_kg double precision check (target_weight_kg between 0 and 1000),
  target_distance_m integer check (target_distance_m > 0),
  target_duration_sec integer check (target_duration_sec > 0),
  rest_seconds integer check (rest_seconds between 0 and 3600),
  target_speed_kmh double precision check (target_speed_kmh > 0 and target_speed_kmh <= 40),
  target_incline_pct double precision check (target_incline_pct between -10 and 40),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 一次训练（Fit 的 workout_sessions，或者练迹网页上记的一次训练）
create table if not exists public.sessions (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  plan_id uuid references public.plans (id) on delete set null,
  date date not null,
  status text not null check (status in ('IN_PROGRESS', 'COMPLETED')),
  started_at timestamptz not null,
  completed_at timestamptz,
  title text check (char_length(title) <= 80),
  notes text check (char_length(notes) <= 2000),
  duration_min integer check (duration_min between 0 and 1440),
  rpe double precision check (rpe between 1 and 10),
  source text not null default 'fit' check (source in ('fit', 'web')),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 每一组：力量组、计时组，以及有氧（有氧是 CARDIO 类型动作的组）
create table if not exists public.sets (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  session_id uuid not null references public.sessions (id) on delete cascade,
  exercise_id uuid not null references public.exercises (id) on delete cascade,
  set_number integer not null check (set_number >= 1),
  status text check (status in ('PENDING', 'EASY', 'HARD', 'PARTIAL', 'FAILED')),
  weight_kg double precision check (weight_kg between 0 and 1000),
  reps integer check (reps between 0 and 1000),
  rpe double precision check (rpe between 5 and 10),
  distance_m integer check (distance_m >= 0),
  duration_sec integer check (duration_sec >= 0),
  speed_kmh double precision check (speed_kmh > 0 and speed_kmh <= 40),
  incline_pct double precision check (incline_pct between -10 and 40),
  avg_hr integer check (avg_hr between 30 and 250),
  kcal integer check (kcal between 0 and 10000),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 练迹身体数据：每人每天一条
create table if not exists public.body_logs (
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  date date not null,
  weight_kg double precision check (weight_kg between 20 and 400),
  body_fat_pct double precision check (body_fat_pct between 1 and 75),
  waist_cm double precision check (waist_cm between 30 and 250),
  steps integer check (steps between 0 and 200000),
  notes text check (char_length(notes) <= 500),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false,
  primary key (user_id, date)
);

-- 练迹饮食：每样食物一行
create table if not exists public.meal_items (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  date date not null,
  meal text not null check (meal in ('早餐', '午餐', '晚餐', '加餐')),
  name text not null check (char_length(name) between 1 and 80),
  unit text check (char_length(unit) <= 80),
  qty double precision not null default 1 check (qty > 0 and qty <= 100),
  kcal double precision not null default 0 check (kcal between 0 and 20000),
  protein_g double precision check (protein_g >= 0),
  carbs_g double precision check (carbs_g >= 0),
  fat_g double precision check (fat_g >= 0),
  src text check (char_length(src) <= 20), -- 练迹现在用 ai / lib / manual
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- 个人资料（练迹「我的」）：每人一行。Fit 估算有氧千卡用 body_logs 里最近一次的体重。
create table if not exists public.profiles (
  user_id uuid primary key default auth.uid() references auth.users (id) on delete cascade,
  sex text check (sex in ('男', '女')),
  age integer check (age between 10 and 100),
  height_cm double precision check (height_cm between 100 and 250),
  goal text,
  level text,
  days_per_week integer check (days_per_week between 1 and 7),
  activity text,
  equipment text,
  injuries text,
  notes text,
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- AI 周点评
create table if not exists public.coach_notes (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users (id) on delete cascade,
  text text not null check (char_length(text) <= 20000),
  created_at timestamptz not null default now(),
  client_modified_at bigint not null,
  server_updated_at timestamptz not null default now(),
  deleted boolean not null default false
);

-- ---------------------------------------------------------------------------
-- 3. 每张表：行级权限、触发器、拉取用的索引
-- ---------------------------------------------------------------------------
do $$
declare
  t text;
begin
  foreach t in array array['exercises', 'plans', 'plan_items', 'sessions', 'sets', 'body_logs', 'meal_items', 'profiles', 'coach_notes'] loop
    -- 只有登录用户能访问，而且只能访问自己的行；未登录（anon）完全没有权限。
    execute format('alter table public.%I enable row level security', t);
    execute format('revoke all on public.%I from anon', t);
    -- 新版项目不会自动授权，要显式给登录用户授权（另见 20261125130000_grants.sql）。
    execute format('grant select, insert, update, delete on public.%I to authenticated', t);
    execute format('grant all on public.%I to service_role', t);
    execute format('drop policy if exists "own rows" on public.%I', t);
    execute format(
      'create policy "own rows" on public.%I for all to authenticated '
      'using (user_id = (select auth.uid())) with check (user_id = (select auth.uid()))', t);

    execute format('drop trigger if exists touch_server_updated_at on public.%I', t);
    execute format(
      'create trigger touch_server_updated_at before insert or update on public.%I '
      'for each row execute function public.touch_server_updated_at()', t);

    execute format('create index if not exists %I on public.%I (user_id, server_updated_at)', t || '_pull_idx', t);
  end loop;

  foreach t in array array['sets', 'plan_items', 'sessions'] loop
    execute format('drop trigger if exists check_same_owner on public.%I', t);
    execute format(
      'create trigger check_same_owner before insert or update on public.%I '
      'for each row execute function public.check_same_owner()', t);
  end loop;
end;
$$;

-- 子表按外键查父行时用的索引
create index if not exists sets_session_idx on public.sets (session_id);
create index if not exists sets_exercise_idx on public.sets (exercise_id);
create index if not exists plan_items_plan_idx on public.plan_items (plan_id);
create index if not exists meal_items_date_idx on public.meal_items (user_id, date);

-- ---------------------------------------------------------------------------
-- 4. 删除自己的账号：账号和所有数据一起删掉（各表都对 auth.users 设了级联删除）
-- ---------------------------------------------------------------------------
create or replace function public.delete_my_account()
returns void
language sql
security definer
set search_path = ''
as $$
  delete from auth.users where id = (select auth.uid());
$$;

revoke all on function public.delete_my_account() from public, anon;
grant execute on function public.delete_my_account() to authenticated;
