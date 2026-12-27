-- StageDeck Initial Schema, Private Storage Bucket, RLS Policies & TTL Cleanup

-- 1. Sessions table
create table if not exists public.sessions (
  id uuid primary key default gen_random_uuid(),
  code char(6) not null unique,
  slide_count int not null,
  privacy_mode boolean not null default true,
  status text not null default 'active',
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '2 hours'),

  constraint sessions_code_format_chk check (code ~ '^[0-9]{6}$'),
  constraint sessions_slide_count_chk check (slide_count > 0 and slide_count <= 500),
  constraint sessions_status_chk check (status in ('active', 'closed'))
);

create index if not exists sessions_code_active_idx
  on public.sessions (code, status, expires_at);

create index if not exists sessions_expiry_idx
  on public.sessions (status, expires_at);

alter table public.sessions enable row level security;

-- Allow anon/authenticated clients (Android controller & Web viewer) to read active, unexpired sessions
drop policy if exists "Read active unexpired sessions" on public.sessions;
create policy "Read active unexpired sessions"
  on public.sessions
  for select
  to anon, authenticated
  using (status = 'active' and expires_at > now());

-- Allow anon/authenticated clients (Android controller) to create a new active session
drop policy if exists "Create active session" on public.sessions;
create policy "Create active session"
  on public.sessions
  for insert
  to anon, authenticated
  with check (
    status = 'active'
    and slide_count > 0
    and code ~ '^[0-9]{6}$'
  );

-- Note: UPDATE and DELETE on public.sessions are intentionally NOT granted to anon/authenticated.
-- Sessions are closed strictly via the `end-session` Edge Function (service_role) or pg_cron TTL cleanup.


-- 2. Private Storage Bucket: `decks`
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'decks',
  'decks',
  false,
  10485760, -- 10 MiB max per WebP slide
  array['image/webp']
)
on conflict (id) do update
set
  public = excluded.public,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

-- Upload Policy: Anon/authenticated clients can upload ONLY under an active session folder
-- matching `{session_id}/slide_{index}.webp`
drop policy if exists "Upload slides to active session folder" on storage.objects;
create policy "Upload slides to active session folder"
  on storage.objects
  for insert
  to anon, authenticated
  with check (
    bucket_id = 'decks'
    and name ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/slide_[0-9]+\.webp$'
    and exists (
      select 1
      from public.sessions s
      where s.id::text = (storage.foldername(name))[1]
        and s.status = 'active'
        and s.expires_at > now()
    )
  );

-- Read/List Policy:
-- Intentionally NO `SELECT` policy for `anon` or `authenticated` on `decks`.
-- This guarantees guests CANNOT list the bucket or enumerate slides directly.
-- Instead, the `get-slide-urls` Edge Function (using service_role) validates the 6-digit `code`
-- against `public.sessions` and issues short-lived signed URLs (120s TTL) for requested slides.
--
-- Alternative (if you prefer header-validated RLS without the get-slide-urls Edge Function):
-- create policy "Read slides with matching session code header"
--   on storage.objects
--   for select
--   to anon, authenticated
--   using (
--     bucket_id = 'decks'
--     and exists (
--       select 1
--       from public.sessions s
--       where s.id::text = (storage.foldername(name))[1]
--         and s.status = 'active'
--         and s.expires_at > now()
--         and s.code = coalesce(current_setting('request.headers', true)::jsonb ->> 'x-session-code', '')
--     )
--   );


-- 3. Auto-Expiry TTL Cleanup (2-hour TTL)
create or replace function public.cleanup_expired_sessions()
returns table (closed_sessions int, deleted_files int)
language plpgsql
security definer
set search_path = public, storage
as $$
declare
  v_closed int := 0;
  v_deleted int := 0;
  v_expired_ids text[];
begin
  with expired as (
    update public.sessions
    set status = 'closed'
    where status = 'active'
      and expires_at < now()
    returning id::text
  )
  select array_agg(id), count(*)::int
  into v_expired_ids, v_closed
  from expired;

  if v_expired_ids is not null and array_length(v_expired_ids, 1) > 0 then
    with removed as (
      delete from storage.objects
      where bucket_id = 'decks'
        and (storage.foldername(name))[1] = any(v_expired_ids)
      returning id
    )
    select count(*)::int into v_deleted from removed;
  end if;

  return query select coalesce(v_closed, 0), coalesce(v_deleted, 0);
end;
$$;

revoke all on function public.cleanup_expired_sessions() from public;
grant execute on function public.cleanup_expired_sessions() to service_role;

-- Enable pg_cron in Supabase Dashboard (Database -> Extensions -> pg_cron)
-- then run the following once in the SQL Editor to schedule cleanup every 10 minutes:
--
-- select cron.schedule(
--   'stagedeck-cleanup-expired-sessions',
--   '*/10 * * * *',
--   $$select public.cleanup_expired_sessions();$$
-- );
