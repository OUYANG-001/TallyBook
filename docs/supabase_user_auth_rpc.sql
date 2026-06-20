-- 基于 app_users 的账号体系（不使用 Supabase auth.users）
-- 目标：App 端通过 RPC(app_register/app_login) 完成注册/登录校验

-- 1) 启用 pgcrypto（用于 crypt/bcrypt）
create extension if not exists pgcrypto;

-- 2) app_users 增加密码哈希字段（bcrypt/crypt）
alter table public.app_users
  add column if not exists password_hash text;

-- 3) 锁住 app_users：禁止 anon 直接 select/insert/update（只允许走 RPC）
-- 注意：若你当前还在用 Table Editor 直接看 app_users，可先不执行 revoke。
alter table public.app_users enable row level security;

revoke all on table public.app_users from anon;
revoke all on table public.app_users from authenticated;

-- 4) 注册：若 username 已存在则报错；否则写入 bcrypt hash 并返回 user_id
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

-- 5) 登录：校验密码，成功返回 user_id；失败报错
create or replace function public.app_login(p_username text, p_password text)
returns uuid
language plpgsql
security definer
as $$
declare
  v_id uuid;
  v_hash text;
begin
  select id, password_hash
    into v_id, v_hash
  from public.app_users
  where username = trim(p_username)
  limit 1;

  if v_id is null then
    raise exception 'user_not_found';
  end if;
  if v_hash is null then
    raise exception 'password_not_set';
  end if;
  if crypt(p_password, v_hash) <> v_hash then
    raise exception 'password_invalid';
  end if;

  return v_id;
end;
$$;

-- 6) 允许 anon 调用 RPC（通过 PostgREST /rpc）
grant execute on function public.app_register(text, text) to anon;
grant execute on function public.app_login(text, text) to anon;

