-- 把一批行标记为已删除（软删除），其他设备下次同步时就会删掉它们。
-- Fit 用 Android 自带的网络接口，发不了 PATCH 请求，所以删除走这个函数。
-- 以调用者身份执行：行级权限照样生效，只能删除自己的行。
-- 删除时间比云端这一行的修改时间还早的话，这次删除会被忽略（以最后修改的为准）。

create or replace function public.mark_deleted(p_table text, p_ids uuid[], p_modified_at bigint)
returns void
language plpgsql
security invoker
set search_path = ''
as $$
begin
  if p_table not in ('exercises', 'plans', 'plan_items', 'sessions', 'sets', 'meal_items', 'coach_notes') then
    raise exception 'unknown table %', p_table;
  end if;
  execute format('update public.%I set deleted = true, client_modified_at = $1 where id = any($2)', p_table)
    using p_modified_at, p_ids;
end;
$$;

revoke all on function public.mark_deleted(text, uuid[], bigint) from public, anon;
grant execute on function public.mark_deleted(text, uuid[], bigint) to authenticated;
