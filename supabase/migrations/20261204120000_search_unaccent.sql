begin;

create extension if not exists unaccent with schema extensions;

create or replace function public.f_unaccent(text)
  returns text
  language sql
  immutable
  strict
  parallel safe
  set search_path = ''
as $$ select extensions.unaccent('extensions.unaccent'::regdictionary, $1) $$;

revoke execute on function public.f_unaccent(text) from public, anon, authenticated;

commit;
