-- =============================================================================
-- 毕业论文附件：TallyBook 云端数据库结构（Supabase / PostgreSQL）
-- 说明：
--   1) 本脚本为「设计稿 + 项目 docs 目录脚本合并」，用于论文附录展示表结构。
--   2) 若 Supabase 线上库已执行过部分脚本，请按节执行或仅导出线上 DDL 作对照。
--   3) 执行顺序：自上而下；profiles 表为早期 Auth 方案，当前 App 以 app_users 为准。
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 0. 扩展
-- -----------------------------------------------------------------------------
create extension if not exists pgcrypto;

-- -----------------------------------------------------------------------------
-- 1. 用户表（自建账号，非 Supabase Auth）
-- -----------------------------------------------------------------------------
create table if not exists public.app_users (
  id uuid primary key default gen_random_uuid(),
  username text not null unique,
  password_hash text,
  created_at timestamptz not null default now()
);

comment on table public.app_users is '应用用户表；登录注册通过 RPC app_login / app_register';
comment on column public.app_users.password_hash is 'bcrypt 密码哈希，由 pgcrypto crypt 生成';

-- -----------------------------------------------------------------------------
-- 2. 记账账单（与 App cloud_records REST 同步）
-- -----------------------------------------------------------------------------
create table if not exists public.cloud_records (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id bigint,
  category_id int not null,
  amount_fen bigint not null,
  note text not null default '',
  time_millis bigint not null,
  type int not null default 1,
  is_deleted boolean not null default false,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

create unique index if not exists uq_cloud_records_user_local
  on public.cloud_records(user_id, local_id)
  where local_id is not null;

create index if not exists idx_cloud_records_user_updated
  on public.cloud_records(user_id, updated_at asc);

comment on table public.cloud_records is '云端账单；type: 0收入 1支出；amount_fen 单位：分';
comment on column public.cloud_records.local_id is 'Android 本地 expense_records.id，用于 upsert 去重';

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

-- -----------------------------------------------------------------------------
-- 3. 分类 / 预算 / 自动记账规则 / 异常预警设置
-- -----------------------------------------------------------------------------
create table if not exists public.cloud_categories (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id int,
  name text not null,
  icon text not null,
  type int not null,
  is_visible int not null default 1,
  sort_order int not null default 0,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  is_deleted boolean not null default false
);

create index if not exists idx_cloud_categories_user_type
  on public.cloud_categories(user_id, type, sort_order, local_id);

create unique index if not exists uq_cloud_categories_user_local
  on public.cloud_categories(user_id, local_id);

comment on table public.cloud_categories is '云端分类；type: 0收入 1支出';

create table if not exists public.cloud_category_budget (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  category_id int not null,
  period_type int not null,
  amount_fen bigint not null,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

create unique index if not exists uq_cloud_category_budget_user_cat_period
  on public.cloud_category_budget(user_id, category_id, period_type);

comment on table public.cloud_category_budget is '分类预算；period_type: 0月 1周';

create table if not exists public.cloud_auto_book_rules (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id bigint,
  type int not null,
  period_type int not null,
  category_id int not null,
  amount_fen bigint not null,
  note text not null default '',
  enabled int not null default 1,
  created_at_millis bigint not null,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  is_deleted boolean not null default false
);

create unique index if not exists uq_cloud_auto_rules_user_local
  on public.cloud_auto_book_rules(user_id, local_id);

comment on table public.cloud_auto_book_rules is '定时/周期自动记账规则';

create table if not exists public.cloud_abnormal_expense_settings (
  user_id uuid primary key references public.app_users(id) on delete cascade,
  enabled boolean not null default false,
  budget_threshold_percent int not null default 10,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

comment on table public.cloud_abnormal_expense_settings is '异常消费预警设置（总开关、预算占比阈值）';

-- -----------------------------------------------------------------------------
-- 4. 用户资料 / 预算汇总 / 功能使用摸底
-- -----------------------------------------------------------------------------
create table if not exists public.cloud_user_public_info (
  user_id uuid primary key references public.app_users(id) on delete cascade,
  nickname text not null default '',
  avatar_url text,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

comment on table public.cloud_user_public_info is '用户昵称与头像 URL（头像文件在 Storage bucket avatars）';

create table if not exists public.cloud_user_budget_summary (
  user_id uuid not null references public.app_users(id) on delete cascade,
  total_month_budget_fen bigint not null default 0,
  total_week_budget_fen bigint not null default 0,
  month_budget_entry_count int not null default 0,
  week_budget_entry_count int not null default 0,
  declared_total_budget_fen bigint,
  source_budgets_max_updated_at timestamptz,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  constraint cloud_user_budget_summary_pkey primary key (user_id)
);

create index if not exists idx_cloud_user_budget_summary_updated
  on public.cloud_user_budget_summary(updated_at desc);

create table if not exists public.cloud_user_feature_usage (
  user_id uuid not null references public.app_users(id) on delete cascade,
  abnormal_expense_alert_enabled boolean not null default false,
  abnormal_budget_threshold_percent int not null default 10,
  robust_median_mad_enabled boolean not null default false,
  auto_book_notification_enabled boolean not null default false,
  scheduled_auto_book_rule_count int not null default 0,
  client_report_count int not null default 0,
  last_reported_at timestamptz,
  last_client_app_version text,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  constraint cloud_user_feature_usage_pkey primary key (user_id),
  constraint cloud_user_feature_usage_threshold_chk
    check (abnormal_budget_threshold_percent >= 1 and abnormal_budget_threshold_percent <= 100)
);

create index if not exists idx_cloud_user_feature_usage_reported
  on public.cloud_user_feature_usage(last_reported_at desc nulls last);

-- -----------------------------------------------------------------------------
-- 5. AI 月总结 / 用户反馈 / 小票图片元数据
-- -----------------------------------------------------------------------------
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

create table if not exists public.cloud_user_feedback (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  content text not null,
  rating int,
  contact text,
  image_count int not null default 0,
  is_deleted boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_feedback_user_created
  on public.cloud_user_feedback(user_id, created_at desc);

create table if not exists public.cloud_user_feedback_images (
  id uuid primary key default gen_random_uuid(),
  feedback_id uuid not null references public.cloud_user_feedback(id) on delete cascade,
  image_path text not null,
  sort_order int not null default 0,
  created_at timestamptz not null default now()
);

create index if not exists idx_feedback_images_feedback
  on public.cloud_user_feedback_images(feedback_id, sort_order asc);

create table if not exists public.receipt_images (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  bucket_id text not null default 'receipt-images',
  object_path text not null,
  file_size bigint,
  mime_type text,
  created_at timestamptz not null default now()
);

create index if not exists idx_receipt_images_user_created
  on public.receipt_images(user_id, created_at desc);

comment on table public.receipt_images is '拍照记账小票图元数据；文件存 Storage bucket receipt-images';

-- -----------------------------------------------------------------------------
-- 6. 通用 updated_at 触发器
-- -----------------------------------------------------------------------------
create or replace function public.tallybook_touch_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists trg_cloud_user_budget_summary_updated on public.cloud_user_budget_summary;
create trigger trg_cloud_user_budget_summary_updated
  before update on public.cloud_user_budget_summary
  for each row execute function public.tallybook_touch_updated_at();

drop trigger if exists trg_cloud_user_feature_usage_updated on public.cloud_user_feature_usage;
create trigger trg_cloud_user_feature_usage_updated
  before update on public.cloud_user_feature_usage
  for each row execute function public.tallybook_touch_updated_at();

-- -----------------------------------------------------------------------------
-- 7. 注册 / 登录 RPC（App 调用 /rest/v1/rpc/app_register、app_login）
-- -----------------------------------------------------------------------------
create or replace function public.app_register(p_username text, p_password text)
returns uuid
language plpgsql
security definer
as $$
declare
  v_id uuid;
begin
  if p_username is null or length(trim(p_username)) = 0 then
    raise exception 'username_empty';
  end if;
  if p_password is null or length(p_password) < 6 then
    raise exception 'password_too_short';
  end if;
  if exists(select 1 from public.app_users where username = trim(p_username)) then
    raise exception 'username_exists';
  end if;
  insert into public.app_users(username, password_hash)
  values (trim(p_username), crypt(p_password, gen_salt('bf')))
  returning id into v_id;
  return v_id;
end;
$$;

create or replace function public.app_login(p_username text, p_password text)
returns uuid
language plpgsql
security definer
as $$
declare
  v_id uuid;
  v_hash text;
begin
  select id, password_hash into v_id, v_hash
  from public.app_users
  where username = trim(p_username)
  limit 1;
  if v_id is null then raise exception 'user_not_found'; end if;
  if v_hash is null then raise exception 'password_not_set'; end if;
  if crypt(p_password, v_hash) <> v_hash then raise exception 'password_invalid'; end if;
  return v_id;
end;
$$;

grant execute on function public.app_register(text, text) to anon;
grant execute on function public.app_login(text, text) to anon;

alter table public.app_users enable row level security;
revoke all on table public.app_users from anon;
revoke all on table public.app_users from authenticated;

-- -----------------------------------------------------------------------------
-- 8. Storage 桶（头像、反馈图、小票图）
-- -----------------------------------------------------------------------------
insert into storage.buckets (id, name, public)
values
  ('avatars', 'avatars', true),
  ('feedback-images', 'feedback-images', true),
  ('receipt-images', 'receipt-images', true)
on conflict (id) do nothing;

-- -----------------------------------------------------------------------------
-- 9. 开发阶段 RLS（论文可注明：上线应启用 RLS + 服务端鉴权）
-- -----------------------------------------------------------------------------
alter table public.cloud_records disable row level security;
alter table public.cloud_categories disable row level security;
alter table public.cloud_category_budget disable row level security;
alter table public.cloud_auto_book_rules disable row level security;
alter table public.cloud_abnormal_expense_settings disable row level security;
alter table public.cloud_user_public_info disable row level security;
alter table public.cloud_user_budget_summary disable row level security;
alter table public.cloud_user_feature_usage disable row level security;
alter table public.cloud_ai_monthly_summaries disable row level security;
alter table public.cloud_user_feedback disable row level security;
alter table public.cloud_user_feedback_images disable row level security;
alter table public.receipt_images disable row level security;

-- =============================================================================
-- 附录 B：Android 本地库 Room（SQLite）— 与云端对照
-- =============================================================================
/*
CREATE TABLE IF NOT EXISTS categories (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  name TEXT NOT NULL,
  icon TEXT NOT NULL,
  type INTEGER NOT NULL,
  isVisible INTEGER NOT NULL,
  sortOrder INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS category_budget (
  ownerUsername TEXT NOT NULL DEFAULT '',
  categoryId INTEGER NOT NULL,
  periodType INTEGER NOT NULL,
  amountFen INTEGER NOT NULL,
  PRIMARY KEY(ownerUsername, categoryId, periodType)
);

CREATE TABLE IF NOT EXISTS expense_records (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  ownerUsername TEXT NOT NULL DEFAULT '',
  cloudId TEXT,
  cloudUpdatedAtMillis INTEGER NOT NULL DEFAULT 0,
  categoryId INTEGER NOT NULL,
  amountFen INTEGER NOT NULL,
  timeMillis INTEGER NOT NULL,
  note TEXT NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS auto_book_rules (
  id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
  type INTEGER NOT NULL,
  periodType INTEGER NOT NULL,
  categoryId INTEGER NOT NULL,
  amountFen INTEGER NOT NULL,
  note TEXT NOT NULL,
  enabled INTEGER NOT NULL,
  createdAtMillis INTEGER NOT NULL
);
*/
