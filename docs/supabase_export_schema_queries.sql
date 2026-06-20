-- =============================================================================
-- Supabase SQL Editor：导出 public 模式数据库结构（复制各段结果到论文/Excel）
-- 用法：每段单独选中 → Run → 结果区右上角 Export CSV
-- =============================================================================

-- 【1】所有表清单
SELECT
  t.table_schema AS schema名,
  t.table_name   AS 表名,
  obj_description(
    (quote_ident(t.table_schema) || '.' || quote_ident(t.table_name))::regclass,
    'pg_class'
  ) AS 表注释
FROM information_schema.tables t
WHERE t.table_schema = 'public'
  AND t.table_type = 'BASE TABLE'
ORDER BY t.table_name;


-- 【2】字段明细（数据字典主表）★ 论文最常用
SELECT
  c.table_name                    AS 表名,
  c.ordinal_position              AS 序号,
  c.column_name                   AS 字段名,
  c.data_type                     AS 数据类型,
  c.character_maximum_length        AS 字符长度,
  c.numeric_precision             AS 数值精度,
  c.column_default                AS 默认值,
  c.is_nullable                   AS 可空,
  col_description(
    (quote_ident(c.table_schema) || '.' || quote_ident(c.table_name))::regclass,
    c.ordinal_position
  ) AS 字段注释
FROM information_schema.columns c
WHERE c.table_schema = 'public'
ORDER BY c.table_name, c.ordinal_position;


-- 【3】仅导出 TallyBook 相关表（过滤 cloud_* / app_users 等）
SELECT
  c.table_name,
  c.ordinal_position,
  c.column_name,
  c.data_type,
  c.is_nullable,
  c.column_default
FROM information_schema.columns c
WHERE c.table_schema = 'public'
  AND (
    c.table_name LIKE 'cloud_%'
    OR c.table_name IN ('app_users', 'receipt_images')
  )
ORDER BY c.table_name, c.ordinal_position;


-- 【4】主键、唯一约束、外键、检查约束
SELECT
  tc.table_name      AS 表名,
  tc.constraint_type AS 约束类型,
  tc.constraint_name AS 约束名,
  string_agg(kcu.column_name, ', ' ORDER BY kcu.ordinal_position) AS 字段,
  ccu.table_name     AS 引用表,
  string_agg(ccu.column_name, ', ' ORDER BY kcu.ordinal_position) AS 引用字段
FROM information_schema.table_constraints tc
JOIN information_schema.key_column_usage kcu
  ON tc.constraint_name = kcu.constraint_name
 AND tc.table_schema = kcu.table_schema
LEFT JOIN information_schema.constraint_column_usage ccu
  ON ccu.constraint_name = tc.constraint_name
 AND ccu.table_schema = tc.table_schema
WHERE tc.table_schema = 'public'
  AND tc.constraint_type IN ('PRIMARY KEY', 'UNIQUE', 'FOREIGN KEY', 'CHECK')
GROUP BY tc.table_name, tc.constraint_type, tc.constraint_name, ccu.table_name
ORDER BY tc.table_name, tc.constraint_type;


-- 【5】索引
SELECT
  schemaname AS schema名,
  tablename  AS 表名,
  indexname  AS 索引名,
  indexdef   AS 索引定义
FROM pg_indexes
WHERE schemaname = 'public'
ORDER BY tablename, indexname;


-- 【6】触发器
SELECT
  event_object_table AS 表名,
  trigger_name       AS 触发器名,
  action_timing      AS 时机,
  event_manipulation AS 事件,
  action_statement   AS 执行语句
FROM information_schema.triggers
WHERE trigger_schema = 'public'
ORDER BY event_object_table, trigger_name;


-- 【7】函数 / RPC（含 app_login、app_register）
SELECT
  n.nspname AS schema名,
  p.proname AS 函数名,
  pg_get_function_identity_arguments(p.oid) AS 参数列表,
  pg_get_function_result(p.oid) AS 返回类型,
  CASE p.prosecdef WHEN true THEN 'SECURITY DEFINER' ELSE 'SECURITY INVOKER' END AS 安全模式,
  l.lanname AS 语言
FROM pg_proc p
JOIN pg_namespace n ON p.pronamespace = n.oid
JOIN pg_language l ON p.prolang = l.oid
WHERE n.nspname = 'public'
ORDER BY p.proname;


-- 【8】表 + 字段 + 类型 合并成「CREATE TABLE 风格」文本（便于贴论文）
SELECT
  c.table_name,
  c.column_name,
  CASE
    WHEN c.data_type = 'character varying' THEN 'varchar(' || c.character_maximum_length || ')'
    WHEN c.data_type = 'numeric' THEN 'numeric(' || c.numeric_precision || ',' || c.numeric_scale || ')'
    WHEN c.data_type = 'timestamp with time zone' THEN 'timestamptz'
    WHEN c.data_type = 'double precision' THEN 'float8'
    ELSE c.data_type
  END AS 类型,
  CASE WHEN c.is_nullable = 'NO' THEN 'NOT NULL' ELSE 'NULL' END AS 空值,
  c.column_default AS 默认值
FROM information_schema.columns c
WHERE c.table_schema = 'public'
ORDER BY c.table_name, c.ordinal_position;


-- 【9】Storage 桶列表
SELECT
  id,
  name,
  public AS 是否公开,
  created_at,
  updated_at
FROM storage.buckets
ORDER BY name;


-- 【10】已启用 RLS 的表及策略（若论文要写安全设计）
SELECT
  schemaname,
  tablename,
  policyname,
  permissive,
  roles,
  cmd,
  qual,
  with_check
FROM pg_policies
WHERE schemaname = 'public'
ORDER BY tablename, policyname;


-- 【11】表行数统计（可选，了解数据量；不是结构导出必需）
SELECT
  relname AS 表名,
  n_live_tup AS 大约行数
FROM pg_stat_user_tables
WHERE schemaname = 'public'
ORDER BY n_live_tup DESC;
