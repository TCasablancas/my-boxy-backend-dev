-- Cadastro de loja pelo app (POST /api/v1/me/seller): guarda as escolhas do formulário
-- no perfil de vendedor e numera os 100 ateliês fundadores.
-- Aplicar à mão ANTES do deploy do BFF que lê as colunas: o BFF lê seller_profiles
-- inteiro (perfil do usuário, Stripe Connect) e falha se elas não existirem.
begin;

alter table public.seller_profiles
  add column ownership_type varchar(20)
    check (ownership_type in ('SOLE_OWNER', 'PARTNER')),
  add column curation_type varchar(30)
    check (curation_type in ('SELF_MADE', 'PARTNER_PRODUCTION', 'PARTNER_RESALE', 'CRAFT_SUPPLIES')),
  add column carrier_shipping_enabled boolean not null default true,
  add column return_period_days smallint not null default 7
    check (return_period_days in (7, 15, 30)),
  add column care_instructions text,
  add column curation_terms_accepted_at timestamptz,
  add column founder_number integer
    check (founder_number between 1 and 100);

-- Dois cadastros ao mesmo tempo não pegam o mesmo número de fundador
create unique index seller_profiles_founder_number_key
  on public.seller_profiles (founder_number)
  where founder_number is not null;

comment on column public.seller_profiles.ownership_type is 'SOLE_OWNER ou PARTNER (sociedade).';
comment on column public.seller_profiles.curation_type is 'Origem dos produtos declarada no cadastro.';
comment on column public.seller_profiles.carrier_shipping_enabled is 'Envia por transportadora (Melhor Envio).';
comment on column public.seller_profiles.return_period_days is 'Prazo de devolução aceito pela loja: 7, 15 ou 30 dias.';
comment on column public.seller_profiles.care_instructions is 'Cuidados com os produtos, mostrados ao comprador.';
comment on column public.seller_profiles.curation_terms_accepted_at is 'Quando o vendedor aceitou os termos de curadoria.';
comment on column public.seller_profiles.founder_number is 'Posição entre os 100 ateliês fundadores; nulo depois do 100º.';

commit;
