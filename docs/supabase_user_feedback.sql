-- 用户意见/反馈（可带图片）
-- 适配你当前的“app_users + cloud_*”思路（不使用 Supabase auth.users）
-- 开发阶段建议：关闭 RLS 便于快速打通

-- 1) 反馈主表：文字、评分、提交时间等
create table if not exists public.cloud_user_feedback (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.app_users(id) on delete cascade,
  content text not null,
  rating int, -- 可选：1~5
  contact text, -- 可选：联系方式/邮箱/手机号
  image_count int not null default 0,
  is_deleted boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_feedback_user_created
  on public.cloud_user_feedback(user_id, created_at desc);

-- 2) 反馈图片表：一条反馈可关联多张图片
create table if not exists public.cloud_user_feedback_images (
  id uuid primary key default gen_random_uuid(),
  feedback_id uuid not null references public.cloud_user_feedback(id) on delete cascade,
  image_path text not null, -- Supabase Storage 的 object path
  sort_order int not null default 0,
  created_at timestamptz not null default now()
);

create index if not exists idx_feedback_images_feedback
  on public.cloud_user_feedback_images(feedback_id, sort_order asc);

-- 3) 开发阶段关闭 RLS（和你现在的同步一致，方便 anon key 直连）
alter table public.cloud_user_feedback disable row level security;
alter table public.cloud_user_feedback_images disable row level security;

-- 4) Storage bucket：feedback-images
-- Supabase 自带的 storage schema 与表一般已存在；这里做创建 bucket
insert into storage.buckets (id, name, public)
values ('feedback-images', 'feedback-images', true)
on conflict (id) do nothing;

-- 5) Storage objects：允许 anon 对该 bucket 上传/读取（开发阶段）
-- 注意：如你项目已经有更严格的 storage policy，这里可能需要调整/冲突处理。
do $$
begin
  -- 如 RLS 已开启，则创建 policy；若未开启则不影响
  begin
    create policy "anon_feedback_objects_insert"
      on storage.objects
      for insert
      to anon
      with check (bucket_id = 'feedback-images');
  exception
    when duplicate_object then null;
  end;

  begin
    create policy "anon_feedback_objects_select"
      on storage.objects
      for select
      to anon
      using (bucket_id = 'feedback-images');
  exception
    when duplicate_object then null;
  end;
end $$;

