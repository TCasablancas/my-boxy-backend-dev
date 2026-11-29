-- CEP de onde a loja despacha (origem do frete no Melhor Envio).
-- Nulo: o BFF usa MELHOR_ENVIO_ORIGIN_POSTAL_CODE.
-- Aplicar à mão ANTES do deploy do BFF que lê a coluna (primeiro local, depois produção).
begin;

alter table public.stores
  add column origin_postal_code varchar(8)
    check (origin_postal_code ~ '^[0-9]{8}$');

comment on column public.stores.origin_postal_code is
  'CEP de origem dos envios da loja, só dígitos. Nulo = CEP padrão do BFF.';

commit;
