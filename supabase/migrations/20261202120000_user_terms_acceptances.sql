-- Aceite dos Termos de Uso e da Política de Privacidade pelo usuário, uma linha por versão.
-- Aplicar à mão ANTES do deploy do BFF.
begin;

create table public.user_terms_acceptances (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.user_profiles(id) on delete cascade,
  terms_version varchar(20) not null,
  created_at timestamptz not null default now(),
  unique (user_id, terms_version)
);
alter table public.user_terms_acceptances enable row level security;

comment on table public.user_terms_acceptances is
  'Aceites dos Termos de Uso e da Política de Privacidade: quem aceitou, qual versão e quando.';
comment on column public.user_terms_acceptances.terms_version is
  'Versão dos termos aceita (data de publicação, ex.: 2026-12-02).';
comment on column public.user_terms_acceptances.created_at is 'Data e hora do aceite.';

commit;
