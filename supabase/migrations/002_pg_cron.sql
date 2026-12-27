-- StageDeck 2-Hour TTL Cleanup via pg_cron

create extension if not exists pg_cron;

do $$
begin
  if exists (select 1 from cron.job where jobname = 'stagedeck-cleanup-expired-sessions') then
    perform cron.unschedule('stagedeck-cleanup-expired-sessions');
  end if;
end
$$;

select cron.schedule(
  'stagedeck-cleanup-expired-sessions',
  '*/10 * * * *',
  $$select public.cleanup_expired_sessions();$$
);
