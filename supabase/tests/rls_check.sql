-- 检查行级权限：两个账号互相看不到、改不了对方的数据。
-- 不会注册真实账号，也不会留下任何数据。
--
-- 用法：先执行 migrations/20261125120000_sync_schema.sql，再在 SQL Editor 里整段执行这个文件。
-- 结果一定会显示一条报错，这是故意的：报错会撤销整个测试，所以测试数据一条都不会留下。
-- 只看报错的文字：
--   「通过：……」说明所有检查都过了；
--   「失败：……」说明哪一项没过；
--   其他报错说明脚本本身没能跑完，把报错文字发给我。

do $$
declare
  a uuid := '00000000-0000-4000-8000-00000000000a';
  b uuid := '00000000-0000-4000-8000-00000000000b';
  ex uuid := gen_random_uuid();
  pl uuid := gen_random_uuid();
  se uuid := gen_random_uuid();
  n int;
  t timestamptz;
begin
  -- 两个临时用户，最后随整个测试一起撤销
  insert into auth.users (id, aud, role, email)
  values (a, 'authenticated', 'authenticated', 'rls-check-a@example.invalid'),
         (b, 'authenticated', 'authenticated', 'rls-check-b@example.invalid');

  -- 未登录：什么都读不到
  perform set_config('role', 'anon', true);
  perform set_config('request.jwt.claims', '{"role":"anon"}', true);
  begin
    select count(*) into n from public.exercises;
    raise exception '失败：未登录也能读 exercises（读到 % 行）', n;
  exception
    when insufficient_privilege then null;
    when others then if sqlerrm like '失败%' then raise; end if;
  end;

  -- 以 A 的身份写入
  perform set_config('role', 'authenticated', true);
  perform set_config('request.jwt.claims', json_build_object('sub', a, 'role', 'authenticated')::text, true);
  insert into public.exercises (id, name, type, client_modified_at) values (ex, '杠铃深蹲', 'WEIGHT', 1000);
  insert into public.plans (id, name, client_modified_at) values (pl, '周四 腿（重）', 1000);
  insert into public.plan_items (id, plan_id, exercise_id, target_sets, target_reps, client_modified_at)
  values (gen_random_uuid(), pl, ex, 4, 3, 1000);
  insert into public.sessions (id, plan_id, date, status, started_at, client_modified_at)
  values (se, pl, current_date, 'COMPLETED', now(), 1000);
  insert into public.sets (id, session_id, exercise_id, set_number, status, weight_kg, reps, client_modified_at)
  values (gen_random_uuid(), se, ex, 1, 'HARD', 140, 3, 1000);
  insert into public.body_logs (date, weight_kg, client_modified_at) values (current_date, 80.75, 1000);
  insert into public.meal_items (id, date, meal, name, kcal, client_modified_at)
  values (gen_random_uuid(), current_date, '午餐', '牛肉', 250, 1000);

  select count(*) into n from public.sets;
  if n <> 1 then raise exception '失败：A 看不到自己刚写的组（看到 % 行）', n; end if;
  select server_updated_at into t from public.exercises where id = ex;
  if t is null then raise exception '失败：没有自动记录服务器写入时间'; end if;

  -- 旧数据不能覆盖新数据
  update public.exercises set name = '旧名字', client_modified_at = 500 where id = ex;
  if (select name from public.exercises where id = ex) <> '杠铃深蹲' then
    raise exception '失败：修改时间更早的写入覆盖了更新的数据';
  end if;
  update public.exercises set name = '杠铃深蹲（高杠）', client_modified_at = 2000 where id = ex;
  if (select name from public.exercises where id = ex) <> '杠铃深蹲（高杠）' then
    raise exception '失败：修改时间更新的写入没有生效';
  end if;

  -- 切换成 B：看不到、改不了 A 的数据
  perform set_config('request.jwt.claims', json_build_object('sub', b, 'role', 'authenticated')::text, true);
  select count(*) into n from public.exercises;
  if n <> 0 then raise exception '失败：B 能看到 A 的动作'; end if;
  select count(*) into n from public.sets;
  if n <> 0 then raise exception '失败：B 能看到 A 的组'; end if;
  select count(*) into n from public.body_logs;
  if n <> 0 then raise exception '失败：B 能看到 A 的体重'; end if;
  select count(*) into n from public.meal_items;
  if n <> 0 then raise exception '失败：B 能看到 A 的饮食'; end if;

  update public.exercises set name = '被 B 改了', client_modified_at = 9999 where id = ex;
  get diagnostics n = row_count;
  if n <> 0 then raise exception '失败：B 能改 A 的动作'; end if;
  delete from public.sessions where id = se;
  get diagnostics n = row_count;
  if n <> 0 then raise exception '失败：B 能删 A 的训练'; end if;

  -- B 冒充 A 写入
  begin
    insert into public.exercises (id, user_id, name, type, client_modified_at)
    values (gen_random_uuid(), a, '冒充 A', 'WEIGHT', 1);
    raise exception '失败：B 能以 A 的身份写入';
  exception when others then if sqlerrm like '失败%' then raise; end if;
  end;

  -- B 把自己的组挂到 A 的训练下（只靠外键拦不住，要靠 check_same_owner）
  begin
    insert into public.sets (id, session_id, exercise_id, set_number, client_modified_at)
    values (gen_random_uuid(), se, ex, 2, 1);
    raise exception '失败：B 能往 A 的训练里加组';
  exception when others then if sqlerrm like '失败%' then raise; end if;
  end;

  -- 切回 A：数据都还在
  perform set_config('request.jwt.claims', json_build_object('sub', a, 'role', 'authenticated')::text, true);
  select count(*) into n from public.sessions where id = se;
  if n <> 1 then raise exception '失败：A 的训练被删掉了'; end if;
  select count(*) into n from public.sets;
  if n <> 1 then raise exception '失败：A 的组数变了（现在 % 行）', n; end if;

  raise exception '通过：所有检查都通过了（这条报错是故意的，测试数据已全部撤销）';
end;
$$;
