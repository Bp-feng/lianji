-- 给登录用户（authenticated）访问这些表的权限。
-- 新版 Supabase 项目建表后，不会再自动把权限授给 anon 和 authenticated，需要手动授权。
-- 授权之后，行级权限规则 "own rows" 照样生效：登录用户能进这些表，但只能看到和修改自己的行。
-- 未登录（anon）依然什么权限都没有。

grant usage on schema public to authenticated;

grant select, insert, update, delete on table
  public.exercises,
  public.plans,
  public.plan_items,
  public.sessions,
  public.sets,
  public.body_logs,
  public.meal_items,
  public.profiles,
  public.coach_notes
to authenticated;

-- service_role 只在服务器端使用（比如以后把练迹的旧数据导入云端），永远不放进 App 或网页。
grant all on table
  public.exercises,
  public.plans,
  public.plan_items,
  public.sessions,
  public.sets,
  public.body_logs,
  public.meal_items,
  public.profiles,
  public.coach_notes
to service_role;
