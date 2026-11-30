-- Cadastro de produto pelo vendedor (POST /api/v1/me/seller/products).
-- Aplicar à mão ANTES do deploy do BFF: o BFF passa a ler as colunas novas de products
-- e todo acesso a produtos falha se elas não existirem.
begin;

-- Fotos dos produtos. Público para leitura (catálogo); só o BFF grava, com a service role.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('product-media', 'product-media', true, 5242880, array['image/jpeg', 'image/png', 'image/webp'])
on conflict (id) do nothing;

alter table public.products
  add column stock_quantity integer check (stock_quantity between 0 and 999),
  add column is_single_piece boolean not null default false,
  add column sale_type varchar(20) not null default 'READY_TO_SHIP'
    check (sale_type in ('READY_TO_SHIP', 'MADE_TO_ORDER')),
  add column preparation_days smallint check (preparation_days between 0 and 60),
  add column created_at timestamptz not null default now();

comment on column public.products.stock_quantity is 'Estoque. Nulo: sem controle (produtos antigos).';
comment on column public.products.is_single_piece is 'Peça única: estoque sempre 1.';
comment on column public.products.sale_type is 'READY_TO_SHIP (pronta entrega) ou MADE_TO_ORDER (sob encomenda).';
comment on column public.products.preparation_days is 'Dias para despachar (preparo ou produção).';

commit;
