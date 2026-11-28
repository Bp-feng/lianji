-- 一次性修正（2026-11-28）：从旧版练迹迁移过来的训练，同一次训练里所有组的 client_modified_at 是同一个数。
-- 网页按云端返回行的顺序排这些组，App 按同步下来的顺序排，同一次训练里动作的先后就不一样。
--
-- 这里把这些组按网页现在排它们的顺序（先按第几组，再按云端返回行的顺序）各加 0、1、2… 毫秒，
-- 两边就都按时间排出同样的顺序。只动网页记的训练（source = 'web'），只动时间完全相同的组。
-- 时间只会变大，触发器允许，并会更新 server_updated_at，手机下次同步会自己拉下来。
--
-- 用法：在 Supabase 后台 → SQL Editor 里，先运行第 1 段看看会改多少组，再运行第 2 段。

-- 第 1 段：预览。tied_sets 是要改时间的组数，sessions 是涉及几次训练。
with t as (
  select st.session_id,
         row_number() over (partition by st.session_id, st.client_modified_at order by st.set_number, st.ctid) - 1 as k
  from public.sets st
  join public.sessions se on se.id = st.session_id
  where se.source = 'web' and not st.deleted and not se.deleted
)
select count(*) filter (where k > 0) as tied_sets, count(distinct session_id) filter (where k > 0) as sessions
from t;

-- 第 2 段：修正。
with t as (
  select st.id,
         row_number() over (partition by st.session_id, st.client_modified_at order by st.set_number, st.ctid) - 1 as k
  from public.sets st
  join public.sessions se on se.id = st.session_id
  where se.source = 'web' and not st.deleted and not se.deleted
)
update public.sets st
set client_modified_at = st.client_modified_at + t.k
from t
where st.id = t.id and t.k > 0;
