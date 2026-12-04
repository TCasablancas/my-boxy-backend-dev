begin;

insert into public.subcategories (id, name, slug, sort_order, category_id, created_at)
values
  ('50000000-0000-0000-0000-000000000025', 'Impressão 3D', 'impressao-3d', 3, 'c0000000-0000-0000-0000-000000000005', now()),
  ('50000000-0000-0000-0000-000000000026', 'Artes gráficas e digitais', 'artes-graficas-e-digitais', 4, 'c0000000-0000-0000-0000-000000000005', now()),
  ('50000000-0000-0000-0000-000000000027', 'Papelaria', 'papelaria', 2, 'c0000000-0000-0000-0000-000000000006', now())
on conflict (id) do nothing;

commit;
