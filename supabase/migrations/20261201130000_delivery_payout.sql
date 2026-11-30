-- Etapa B: entrega (transportadora, em mãos, retirada com handshake) e repasse ao vendedor.
-- Aplicar à mão ANTES do deploy do BFF que lê as colunas novas.
begin;

alter table public.orders
  add column transferred_at timestamptz,
  add column handshake_attempts smallint not null default 0;

comment on column public.orders.transferred_at is 'Quando o repasse (Stripe transfer) ao vendedor foi feito.';
comment on column public.orders.handshake_attempts is 'Códigos de handshake errados informados pelo vendedor (bloqueia após 5).';

-- Repasse: pedidos recebidos e ainda sem transferência
create index orders_payout_pending_idx on public.orders (delivered_at)
  where status = 'DELIVERED' and stripe_transfer_id is null;

commit;
