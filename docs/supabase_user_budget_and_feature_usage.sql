-- =============================================================================
-- 用户预算总览 + 功能开关/使用率摸底（与 app_users、cloud_category_budget 配套）
-- 预算周期类型与客户端一致：0=月预算，1=周预算（见 BudgetPeriodTypes）
-- 开发阶段可按你现有表一样先关闭 RLS；上线请改为 RLS + 仅服务端/Edge 写入
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 表一：每个用户的预算总额 + 按「预算周期类型」拆分的分配金额（月 / 周）
-- 说明：金额建议由客户端或服务端根据 cloud_category_budget 聚合后 upsert；
--       也可仅作缓存表，与明细表 cloud_category_budget 同时存在。
-- -----------------------------------------------------------------------------

create table if not exists public.cloud_user_budget_summary (
  user_id uuid not null
    references public.app_users(id) on delete cascade,

  -- 月周期：所有「period_type = 0」的分类预算金额加总（单位：分，与 amount_fen 一致）
  total_month_budget_fen bigint not null default 0,

  -- 周周期：所有「period_type = 1」的分类预算金额加总（单位：分）
  total_week_budget_fen bigint not null default 0,

  -- 月周期下有多少条分类预算记录（行数，用于核对是否只设了总额等）
  month_budget_entry_count int not null default 0,

  -- 周周期下有多少条分类预算记录（行数）
  week_budget_entry_count int not null default 0,

  -- 可选：月/周合计占「用户自填总预算」的比例分析等；无则填 0
  declared_total_budget_fen bigint,

  -- 明细行最后参与汇总的时间（便于判断缓存是否过期）
  source_budgets_max_updated_at timestamptz,

  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),

  constraint cloud_user_budget_summary_pkey primary key (user_id)
);

create index if not exists idx_cloud_user_budget_summary_updated
  on public.cloud_user_budget_summary(updated_at desc);

comment on table public.cloud_user_budget_summary is
'用户预算汇总表：记录每位用户在「月周期」「周周期」下的预算总额及条目数，用于总览与统计。';

comment on column public.cloud_user_budget_summary.user_id is
'用户 ID，对应 app_users.id，一名用户一行汇总。';

comment on column public.cloud_user_budget_summary.total_month_budget_fen is
'月周期预算总额（分）：对 cloud_category_budget 中 period_type=0 的 amount_fen 求和。';

comment on column public.cloud_user_budget_summary.total_week_budget_fen is
'周周期预算总额（分）：对 cloud_category_budget 中 period_type=1 的 amount_fen 求和。';

comment on column public.cloud_user_budget_summary.month_budget_entry_count is
'月周期预算条目数：period_type=0 的记录条数。';

comment on column public.cloud_user_budget_summary.week_budget_entry_count is
'周周期预算条目数：period_type=1 的记录条数。';

comment on column public.cloud_user_budget_summary.declared_total_budget_fen is
'用户声明的总预算（分，可选）：若产品有「总预算」独立字段可填；无则 NULL。';

comment on column public.cloud_user_budget_summary.source_budgets_max_updated_at is
'来源表 cloud_category_budget 参与本次汇总时的最大 updated_at，用于缓存新鲜度。';

comment on column public.cloud_user_budget_summary.updated_at is
'本汇总行最后更新时间。';

comment on column public.cloud_user_budget_summary.created_at is
'本汇总行首次创建时间。';

-- 自动维护 updated_at（若与现有函数重名，可删掉本段改由客户端写入 updated_at）
create or replace function public.tallybook_touch_updated_at()
returns trigger
language plpgsql
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;

drop trigger if exists trg_cloud_user_budget_summary_updated on public.cloud_user_budget_summary;
create trigger trg_cloud_user_budget_summary_updated
  before update on public.cloud_user_budget_summary
  for each row execute function public.tallybook_touch_updated_at();

alter table public.cloud_user_budget_summary disable row level security;

-- -----------------------------------------------------------------------------
-- 表二：预算预警、第二层异常检测、自动记账等开关（用于使用率/功能摸底）
-- 建议 App 在同步元数据或定时心跳时 upsert；可与 cloud_abnormal_expense_settings 并存，
-- 本表侧重「多开关合一」便于运营统计。
-- -----------------------------------------------------------------------------

create table if not exists public.cloud_user_feature_usage (
  user_id uuid not null
    references public.app_users(id) on delete cascade,

  -- 是否开启「异常消费预警」总开关（对应客户端 AbnormalExpensePrefs.isEnabled）
  abnormal_expense_alert_enabled boolean not null default false,

  -- 预算阈值百分比 1–100（与异常预警里「占分类预算百分比」一致，便于分析）
  abnormal_budget_threshold_percent int not null default 10,

  -- 是否开启「同类支出稳健检测（中位数+MAD）」第二层（对应 isRobustMedianMadEnabled）
  robust_median_mad_enabled boolean not null default false,

  -- 是否开启「通知监听自动记账」（对应 SharedPreferences auto_book / ZidongJizhangActivity.KEY_ENABLED）
  auto_book_notification_enabled boolean not null default false,

  -- 定时/周期记账规则条数（可选，来自本地 auto_book_rules 或云端 cloud_auto_book_rules 条数）
  scheduled_auto_book_rule_count int not null default 0,

  -- 客户端上报本行数据的次数（用于观察有多少活跃用户会上报）
  client_report_count int not null default 0,

  -- 客户端最后一次上报时间（由客户端写入；服务端也可用 now() 在 upsert 时刷新）
  last_reported_at timestamptz,

  -- 可选：App 版本号，便于按版本看功能使用率
  last_client_app_version text,

  updated_at timestamptz not null default now(),
  created_at timestamptz not null default now(),

  constraint cloud_user_feature_usage_pkey primary key (user_id),

  constraint cloud_user_feature_usage_threshold_chk
    check (abnormal_budget_threshold_percent >= 1 and abnormal_budget_threshold_percent <= 100),
  constraint cloud_user_feature_usage_counts_chk
    check (
      scheduled_auto_book_rule_count >= 0
      and client_report_count >= 0
    )
);

create index if not exists idx_cloud_user_feature_usage_reported
  on public.cloud_user_feature_usage(last_reported_at desc nulls last);

comment on table public.cloud_user_feature_usage is
'用户功能开关与摸底表：汇总预算预警、第二层异常检测、自动记账相关开关及简单计数，用于分析使用率。';

comment on column public.cloud_user_feature_usage.user_id is
'用户 ID，对应 app_users.id，一名用户一行。';

comment on column public.cloud_user_feature_usage.abnormal_expense_alert_enabled is
'是否开启异常消费预警总开关（打开软件时检测最近支出是否异常等）。';

comment on column public.cloud_user_feature_usage.abnormal_budget_threshold_percent is
'异常预警中「单次消费占分类月预算」的触发百分比阈值（1–100）。';

comment on column public.cloud_user_feature_usage.robust_median_mad_enabled is
'是否开启第二层「中位数+MAD」同类支出稳健异常检测。';

comment on column public.cloud_user_feature_usage.auto_book_notification_enabled is
'是否开启基于系统通知的自动记账（监听通知解析金额入账）。';

comment on column public.cloud_user_feature_usage.scheduled_auto_book_rule_count is
'定时/周期自动记账规则条数（日/周/月规则），用于了解自动记账功能使用深度。';

comment on column public.cloud_user_feature_usage.client_report_count is
'客户端累计上报次数（每次同步或打开设置时 +1，可按产品定义）。';

comment on column public.cloud_user_feature_usage.last_reported_at is
'客户端最后一次上报本记录的时间。';

comment on column public.cloud_user_feature_usage.last_client_app_version is
'最后一次上报时的 App 版本号（可选）。';

comment on column public.cloud_user_feature_usage.updated_at is
'行级最后更新时间。';

comment on column public.cloud_user_feature_usage.created_at is
'行级首次创建时间。';

drop trigger if exists trg_cloud_user_feature_usage_updated on public.cloud_user_feature_usage;
create trigger trg_cloud_user_feature_usage_updated
  before update on public.cloud_user_feature_usage
  for each row execute function public.tallybook_touch_updated_at();

alter table public.cloud_user_feature_usage disable row level security;
