-- Cobrança Pix do carrinho: um pagamento (PaymentIntent) para N pedidos, um por loja.
-- Aplicar à mão ANTES do deploy do BFF que lê payments e orders.payment_id.
-- orders está vazia (o checkout nunca gravou pedido), então as correções abaixo são seguras.
begin;

create table public.payments (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.user_profiles(id) on delete restrict,
  stripe_payment_intent_id varchar(255) unique,
  amount numeric(12, 2) not null check (amount > 0),
  platform_fee_amount numeric(12, 2) not null default 0,
  status varchar(20) not null default 'PENDING'
    check (status in ('PENDING', 'PAID', 'FAILED', 'EXPIRED')),
  pix_copia_e_cola text,
  pix_qr_image_url text,
  expires_at timestamptz,
  paid_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index payments_user_id_idx on public.payments (user_id, created_at desc);
alter table public.payments enable row level security;

comment on table public.payments is 'Pagamento do comprador (um PaymentIntent Pix) que cobre um ou mais pedidos.';

-- Pedido aponta para o pagamento; o PaymentIntent fica em payments (vários pedidos, um Pix).
alter table public.orders add column payment_id uuid references public.payments(id) on delete restrict;
create index orders_payment_id_idx on public.orders (payment_id);
alter table public.orders drop constraint orders_stripe_payment_intent_id_key;

-- store_id é a loja do catálogo (stores), como em products.store_id; antes apontava para seller_profiles.
alter table public.orders drop constraint orders_store_id_fkey;
alter table public.orders add constraint orders_store_id_fkey
  foreign key (store_id) references public.stores(id) on delete restrict;

-- Eventos de webhook já processados (a Stripe pode reenviar o mesmo evento).
create table public.stripe_events (
  id varchar(255) primary key,
  type varchar(100) not null,
  received_at timestamptz not null default now()
);
alter table public.stripe_events enable row level security;

commit;
