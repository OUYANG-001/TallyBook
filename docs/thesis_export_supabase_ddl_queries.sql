-- =============================================================================
-- 从「已部署的 Supabase 项目」导出结构（在 SQL Editor 中执行，结果复制到论文）
-- 不含业务数据，仅结构说明
-- =============================================================================

-- 1) 列出本应用相关 public 表
select table_name
from information_schema.tables
where table_schema = 'public'
  and table_type = 'BASE TABLE'
order by table_name;

-- 2) 导出各表字段说明（论文「数据字典」可用）
select
  c.table_name,
  c.column_name,
  c.data_type,
  c.character_maximum_length,
  c.column_default,
  c.is_nullable,
  col_description(
    (quote_ident(c.table_schema) || '.' || quote_ident(c.table_name))::regclass,
    c.ordinal_position
  ) as column_comment
from information_schema.columns c
where c.table_schema = 'public'
  and c.table_name like 'cloud_%'
     or c.table_name in (
       'app_users',
       'receipt_images',
       'cloud_user_public_info'
     )
order by c.table_name, c.ordinal_position;

-- 3) 导出主键 / 唯一索引 / 外键
select
  tc.table_name,
  tc.constraint_type,
  tc.constraint_name,
  kcu.column_name,
  ccu.table_name as foreign_table,
  ccu.column_name as foreign_column
from information_schema.table_constraints tc
left join information_schema.key_column_usage kcu
  on tc.constraint_name = kcu.constraint_name
  and tc.table_schema = kcu.table_schema
left join information_schema.constraint_column_usage ccu
  on ccu.constraint_name = tc.constraint_name
  and ccu.table_schema = tc.table_schema
where tc.table_schema = 'public'
  and tc.table_name like 'cloud_%'
     or tc.table_name in ('app_users', 'receipt_images', 'cloud_user_public_info')
order by tc.table_name, tc.constraint_type;

-- 4) 列出 RPC 函数（注册登录等）
select
  p.proname as function_name,
  pg_get_function_identity_arguments(p.oid) as arguments
from pg_proc p
join pg_namespace n on p.pronamespace = n.oid
where n.nspname = 'public'
  and p.proname in ('app_register', 'app_login')
order by p.proname;
