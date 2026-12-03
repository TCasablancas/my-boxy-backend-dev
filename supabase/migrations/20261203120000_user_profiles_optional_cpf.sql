begin;

alter table public.user_profiles alter column cpf_encrypted drop not null;
alter table public.user_profiles alter column cpf_hash drop not null;
alter table public.user_profiles alter column has_cpf_registered set default false;
alter table public.user_profiles alter column has_store_registered set default false;

commit;
