begin;

alter table public.home_banners
  add column title    text check (length(btrim(title)) between 1 and 60),
  add column subtitle text check (length(btrim(subtitle)) between 1 and 80),
  add constraint home_banners_subtitle_needs_title check (subtitle is null or title is not null);

commit;
