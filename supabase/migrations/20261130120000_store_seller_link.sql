-- Liga a loja do catálogo (stores) ao vendedor (seller_profiles).
-- Cada vendedor tem no máximo uma loja no catálogo; as lojas de demonstração ficam sem vendedor.
-- Aplicar à mão ANTES do deploy do BFF: o BFF passa a ler stores.seller_profile_id e todo
-- acesso a stores (home, produto, carrinho, frete) falha se a coluna não existir.
begin;

alter table public.stores
  add column seller_profile_id uuid unique
    references public.seller_profiles(id) on delete set null;

comment on column public.stores.seller_profile_id is
  'Vendedor dono da loja. Nulo: loja de demonstração sem vendedor.';

-- Vendedores já cadastrados ganham a loja no catálogo. Endereço de origem: o de origem do
-- vendedor (SELLER_ORIGIN/BOTH), senão o principal, senão o mais recente; sem endereço, vazio.
insert into public.stores (name, location, image, rating, origin_postal_code, seller_profile_id)
select
  s.store_name,
  coalesce(a.city || ' - ' || a.state, ''),
  coalesce(s.logo_url, ''),
  0,
  case when length(regexp_replace(a.postal_code, '\D', '', 'g')) = 8
       then regexp_replace(a.postal_code, '\D', '', 'g') end,
  s.id
from public.seller_profiles s
left join lateral (
  select ua.city, ua.state, ua.postal_code
  from public.user_addresses ua
  where ua.user_id = s.user_id
  order by (ua.address_type in ('SELLER_ORIGIN', 'BOTH')) desc, ua.is_primary desc, ua.created_at desc
  limit 1
) a on true
where not exists (select 1 from public.stores st where st.seller_profile_id = s.id);

commit;
