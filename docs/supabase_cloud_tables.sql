-- 后端扩展表（不使用 auth.users）：分类/预算/自动记账/异常预警设置
-- 开发阶段：为便于 anon key 直连写入，这里先关闭 RLS（UNRESTRICTED）

-- 1) 分类（与本地 Category 对齐）
create table if not exists public.cloud_categories (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id int,
  name text not null,
  icon text not null,
  type int not null,          -- 0收入 1支出
  is_visible int not null default 1,
  sort_order int not null default 0,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  is_deleted boolean not null default false
);

create index if not exists idx_cloud_categories_user_type
  on public.cloud_categories(user_id, type, sort_order, local_id);

-- 以 (user_id, local_id) 作为同步主键（便于 merge duplicates）
create unique index if not exists uq_cloud_categories_user_local
  on public.cloud_categories(user_id, local_id);

-- 2) 分类预算（与本地 CategoryBudgetEntity 对齐）
create table if not exists public.cloud_category_budget (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  category_id int not null,
  period_type int not null,   -- 0月 1周（与 BudgetPeriodTypes 一致）
  amount_fen bigint not null,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

create unique index if not exists uq_cloud_category_budget_user_cat_period
  on public.cloud_category_budget(user_id, category_id, period_type);

-- 3) 自动记账规则（与本地 AutoBookRuleEntity 对齐）
create table if not exists public.cloud_auto_book_rules (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  local_id bigint,
  type int not null,          -- 0收入 1支出
  period_type int not null,   -- 0每天 1每周 2每月（与 AutoBookPeriodTypes 一致）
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

-- 4) 异常消费预警设置（与你的 AbnormalExpensePrefs 对齐）
create table if not exists public.cloud_abnormal_expense_settings (
  user_id uuid primary key references public.app_users(id) on delete cascade,
  enabled boolean not null default false,
  budget_threshold_percent int not null default 10,
  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now()
);

-- 开发阶段关闭 RLS（上线前请改为启用 RLS + 服务端鉴权/Edge Function）
alter table public.cloud_categories disable row level security;
alter table public.cloud_category_budget disable row level security;
alter table public.cloud_auto_book_rules disable row level security;
alter table public.cloud_abnormal_expense_settings disable row level security;
