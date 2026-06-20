-- 记账账单云端表（与 App 端 SupabaseSyncService / cloud_records REST 对齐）
-- 在 Supabase SQL Editor 中执行；若表已存在请对照字段是否一致。

create table if not exists public.cloud_records (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id bigint,
  category_id int not null,
  amount_fen bigint not null,
  note text not null default '',
  time_millis bigint not null,
  type int not null default 1,          -- 0 收入 1 支出
  is_deleted boolean not null default false,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

-- 同步 upsert：同一用户下 local_id 唯一（App POST Prefer: resolution=merge-duplicates）
create unique index if not exists uq_cloud_records_user_local
  on public.cloud_records(user_id, local_id)
  where local_id is not null;

create index if not exists idx_cloud_records_user_updated
  on public.cloud_records(user_id, updated_at asc);

-- 开发阶段：允许 anon key 直连（与 docs/supabase_app_users.sql 一致）
alter table public.cloud_records disable row level security;

-- 可选：自动维护 updated_at
create or replace function public.set_cloud_records_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists trg_cloud_records_updated_at on public.cloud_records;
create trigger trg_cloud_records_updated_at
  before update on public.cloud_records
  for each row execute function public.set_cloud_records_updated_at();
