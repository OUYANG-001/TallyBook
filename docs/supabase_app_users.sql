-- 自建用户表（不使用 auth.users）
create table if not exists public.app_users (
  id uuid primary key default gen_random_uuid(),
  username text not null unique,
  created_at timestamptz not null default now()
);

-- 注意：如果你要走“原先方案”（不走 Supabase Auth），建议开发阶段先关闭 RLS
-- 否则 anon key 无法通过 auth.uid() 做隔离。
alter table public.app_users disable row level security;
alter table public.cloud_records disable row level security;

-- 确保 cloud_records.user_id 外键（如果你想要）
-- 注意：若你已存在 cloud_records 表且有数据，先确认数据一致再加外键。
-- alter table public.cloud_records
--   add constraint cloud_records_user_fk
--   foreign key (user_id) references public.app_users(id) on delete cascade;
