-- Entrega por região: na região do vendedor (cidade da loja + cidades que ele escolhe) só há
-- opções locais (em mãos, retirada, entrega própria); fora dela, só transportadoras.
-- Aplicar à mão ANTES do deploy do BFF.
begin;

create table public.seller_delivery_cities (
  id uuid primary key default gen_random_uuid(),
  seller_profile_id uuid not null references public.seller_profiles(id) on delete cascade,
  city varchar(100) not null,
  state varchar(2) not null check (state ~ '^[A-Z]{2}$'),
  created_at timestamptz not null default now(),
  unique (seller_profile_id, city, state)
);
alter table public.seller_delivery_cities enable row level security;

comment on table public.seller_delivery_cities is
  'Cidades da região do vendedor, além da cidade da loja, onde ele entrega em mãos/própria e o comprador retira.';

-- Entrega própria: valor cobrado pelo vendedor para entregar na região (por produto, por ora)
alter table public.products
  add column local_delivery_price numeric(10, 2) check (local_delivery_price >= 0);

comment on column public.products.local_delivery_price is
  'Valor da entrega própria do vendedor na região. Nulo: sem entrega própria para este produto.';

alter table public.orders drop constraint orders_delivery_type_check;
alter table public.orders add constraint orders_delivery_type_check
  check (delivery_type in ('SHIPPING_CARRIER', 'HANDSHAKE_LOCAL', 'PICKUP_LOCAL', 'SELLER_DELIVERY', 'DIGITAL_DELIVERY'));

commit;
