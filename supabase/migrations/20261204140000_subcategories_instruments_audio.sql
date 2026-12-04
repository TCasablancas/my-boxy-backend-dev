begin;

insert into public.subcategories (id, name, slug, sort_order, category_id, created_at)
values
  ('50000000-0000-0000-0000-000000000028', 'Luteria e cordas', 'luteria-e-cordas', 1, 'c0000000-0000-0000-0000-000000000011', now()),
  ('50000000-0000-0000-0000-000000000029', 'Percussão', 'percussao', 2, 'c0000000-0000-0000-0000-000000000011', now()),
  ('50000000-0000-0000-0000-000000000030', 'Sopro', 'sopro', 3, 'c0000000-0000-0000-0000-000000000011', now()),
  ('50000000-0000-0000-0000-000000000031', 'Áudio e acessórios', 'audio-e-acessorios', 4, 'c0000000-0000-0000-0000-000000000011', now())
on conflict (id) do nothing;

commit;
