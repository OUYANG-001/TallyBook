-- AI 月总结表（与 SupabaseAiSummaryService 读取字段一致）
-- 若 App Logcat 显示 http=200 但 body=[]，多为 RLS 拦截 anon 读取（Table Editor 仍能看到数据）

create table if not exists public.cloud_ai_monthly_summaries (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  summary_month date not null,
  summary_time timestamptz not null default now(),
  ai_summary text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create unique index if not exists uq_cloud_ai_monthly_summaries_user_month
  on public.cloud_ai_monthly_summaries(user_id, summary_month);

create index if not exists idx_cloud_ai_monthly_summaries_user_time
  on public.cloud_ai_monthly_summaries(user_id, summary_time desc);

comment on column public.cloud_ai_monthly_summaries.summary_month is
  '自然月首日，如 2026-05-01；App 端按 eq.2026-05-01 查询';

-- 开发阶段：允许 anon key 读取（与 cloud_records 一致）
alter table public.cloud_ai_monthly_summaries disable row level security;

-- 若必须开启 RLS，可改用策略（二选一，不要与 disable 同时使用）：
-- alter table public.cloud_ai_monthly_summaries enable row level security;
-- create policy "anon_read_ai_summaries" on public.cloud_ai_monthly_summaries
--   for select to anon using (true);
