# Status do projeto

Última atualização: 2026-12-04 (sugestões da busca com tipo).
Agentes: atualizem este arquivo ao terminar uma tarefa.

## Feito
- **Catálogo público:** produtos (`GET /api/products`, `/{id}`, `/{id}/related`, filtros via `ProductSpecifications`; respostas incluem estoque, favoritos, vendas, desconto, avaliações e detalhes opcionais), lojas (`/api/stores`), categorias (`/api/categories`), menu (`/api/menu`).
- **Sugestões da busca (branch `feature/product-search-suggestions`):** `GET /api/products/suggestions?q=&limit=` (público, operationId `listSuggestions`) → `List<String>` com nomes de produtos, subcategorias e categorias que contêm `q` (sem diferenciar maiúsculas). Começam com `q` primeiro, depois só contêm; alfabético (pt-BR) em cada grupo; sem repetidos. `q` com menos de 2 caracteres → `[]`; `limit` padrão 8, ajustado para 1–20. Cada fonte é limitada no banco (`LIMIT`); `%`/`_` do termo são literais. Sem mudança de schema. Testes em `ProductSuggestionsControllerTests` (H2). `./mvnw -B test` em 2026-12-04: 287 testes, 0 falhas.
- **Busca sem acentos (ADR-0006, branch `feature/search-unaccent`):** `GET /api/products?name=` e `GET /api/products/suggestions?q=` ignoram acentos ("ceramica" acha "Cerâmica"); sugestões não repetem nomes que só diferem no acento e devolvem a grafia original. Contrato igual. Usa `public.f_unaccent` (extensão `unaccent`): migration `supabase/migrations/20261204120000_search_unaccent.sql` (**aplicar à mão ANTES do deploy**, senão busca por nome e sugestões dão 500). No H2 dos testes a função é um alias Java (`src/test/resources/db/h2-functions.sql`). `./mvnw -B test` em 2026-12-04: 290 testes, 0 falhas.
- **Sugestões da busca com tipo (branch `feature/search-suggestions-typed`):** `GET /api/products/suggestions/detailed?q=&limit=` (público, operationId `listDetailedSuggestions`) → `List<SearchSuggestionDTO>` `{label, type, id}`; `type` = `PRODUCT`/`SUBCATEGORY`/`CATEGORY`; `id` é da subcategoria/categoria e `null` (nullable no OpenAPI) para produto. Mesmas regras de `q`, `limit`, acentos e ordem do endpoint de texto. Texto repetido entre fontes fica com subcategoria, depois categoria, depois produto (grafia do item que ficou). `GET /api/products/suggestions` continua `List<String>`, agora com os labels da lista detalhada: quando produto e subcategoria/categoria têm o mesmo texto, sai a grafia da subcategoria/categoria (ex.: "Vasos" em vez de "vasos"). `findNameSuggestions` de subcategoria/categoria devolvem `NameIdSuggestion(id, name)`. Sem mudança de schema. `./mvnw -B test` em 2026-12-04: 295 testes, 0 falhas.
- **Auth via BFF (Supabase Auth):** `POST /api/auth/login`, `POST /api/auth/signup` (cria usuário no Auth + `user_profiles` com CPF já cifrado no INSERT + endereço principal numa transação; desfaz no Auth com service role, com 1 nova tentativa, se o perfil falhar; repetir o cadastro de conta órfã (confirmada ou não) com a mesma senha conclui o perfil sem novo `/signup`, conferindo a senha no banco com pgcrypto; com outra senha é 409, inclusive quando o `/signup` de e-mail não confirmado devolve o usuário existente; envio duplicado simultâneo devolve 409 `email` sem apagar a conta que concluiu; se o Auth não responder, remove o usuário criado nesse meio-tempo antes do 503), `POST /api/auth/set-password`.
  - Checagem prévia de disponibilidade: `/api/auth/signup/check-alias` e `/api/auth/signup/check-cpf`.
  - `address` é opcional no signup: sem ele, só o perfil é criado (o endereço fica para o primeiro checkout).
- **Home (ADR-0002):** `GET /api/home/banners` (público; até 8 banners no ar, ordem `sort_order`, `Cache-Control: public, max-age=300`, ETag/304; link inválido sai nulo) e `GET /api/v1/me/home-header` (JWT; só `display_name`, `alias` e `location{city,state}` do endereço principal; 404 sem perfil).
  - Tabela `public.home_banners` + bucket `home-banners`: migration em `supabase/migrations/20261015120000_home_banners.sql` (aplicar à mão); seed só de dev em `supabase/seed/home_banners_dev.sql`.
  - Título e subtítulo opcionais (ADR-0007): `title` e `subtitle` (nullable) no `GET /api/home/banners`; vazio/só espaços sai `null` e `subtitle` só vem com `title`. Migration `supabase/migrations/20261204150000_home_banners_title_subtitle.sql` precisa ser aplicada antes do deploy (sem as colunas a query do Hibernate quebra).
  - Renovação de sessão: `POST /api/auth/refresh` `{refresh_token}` → 200 no formato do login (o Supabase gira o refresh token; o app guarda o novo); token inválido, usado ou expirado → 401.
  - Reenvio do link de confirmação: `POST /api/auth/signup/resend-confirmation` `{email}` → sempre 202 (não revela se a conta existe), 429 com `Retry-After` quando o Supabase limita.
  - Login: e-mail não confirmado → 403 (não mais 401); conta do Auth sem perfil → 409 `email` pedindo para refazer o cadastro (antes tentava criar perfil sem CPF e dava 500); 429 repassado.
  - Erros mapeados: 400 (campos em snake_case, sempre com `fieldErrors`, inclusive CPF, alias, telefone, senha fraca e e-mail recusado pelo Supabase), 409 só para conflito real (e-mail/alias/CPF em uso, com o campo em `fieldErrors`), 429 (rate limit do Supabase, sempre com `Retry-After`: o do Supabase, o "after N seconds" da mensagem ou 600 s para e-mail / 60 s para requisições; header exposto no CORS), 500 (falha ao gravar o perfil que não é conflito), 502/503 (falha do provedor).
  - `POST /api/auth/register` (deprecated) foi **removido** em 2026-11-21: criava usuário no Auth e falhava no perfil sem CPF.
- **Avaliações de produto (ADR-0003, branch `feat/product-reviews`):** `GET /api/v1/products/{productId}/reviews/summary` (média, total e 5 barras de 5 a 1) e `GET /api/v1/products/{productId}/reviews?ratings=5,4&cursor=&limit=` (lista infinita por cursor `created_at`+`id`, mais recentes primeiro; 400 com `fieldErrors` para `ratings`/`cursor`/`limit`; 404 sem produto). Públicas, `max-age=60`. Autor sai como "Ana S." (anonimizado: "Usuário MyBoxy"), sem id/e-mail. `ReviewService` já atende loja (`ReviewTarget.STORE`), falta só o controller.
  - Tabelas `reviews`, `review_photos`, `review_likes`: migration `supabase/migrations/20261118120000_reviews.sql` (**aplicar à mão** antes do deploy, senão as rotas respondem 500; testada num Postgres 16 local).
  - Fase 2: criar/editar avaliação, curtir, upload de fotos (bucket `review-photos`), curtidas do usuário logado, rotas da loja. `products.reviews` e `stores.rating` ainda não são derivados de `reviews`.
- **Favoritar produto e curtir avaliação (branch `feature/favorites-and-review-likes`):** rotas do usuário logado em `/api/v1/me/**` (`ReactionController`, tag `Reactions`). `PUT`/`DELETE /api/v1/me/favorites/products/{productId}` e `PUT`/`DELETE /api/v1/me/likes/reviews/{reviewId}` ligam/desligam de forma idempotente e devolvem `{active, count}` (`count` = curtidas atualizadas; null no favorito). `GET /api/v1/me/favorites/products?ids=` e `GET /api/v1/me/likes/reviews?ids=` devolvem quais ids (máx. 50) estão ligados. 404 sem alvo (avaliação precisa estar `PUBLISHED`); 409 ao curtir a própria avaliação. Rotas públicas não mudaram.
  - Tabela `product_favorites` (por usuário): migration `supabase/migrations/20261121120000_product_favorites.sql` (**aplicar à mão** antes do deploy). `products.is_favorite` (global) fica no contrato, mas está obsoleto; remover depois.
- **Produto customizável (`is_custom`):** `GET /api/products`, `/{id}` e `/{id}/related` trazem `isCustom` (boolean, padrão `false`). Coluna `products.is_custom`: migration `supabase/migrations/20261120130000_product_is_custom.sql` (**aplicar à mão** antes do deploy). Base para selos na tela e, depois, promoções e alertas.
- **Galeria de mídias do produto (ADR-0004, branch `feat/product-media`):** `GET /api/products/{id}` traz `media` (imagens e vídeos em ordem: `type`, `url`, `thumbnailUrl`); sem mídias cadastradas, devolve a `main_image` como única imagem. `mainImage` continua no contrato.
  - Tabela `product_media`: migration `supabase/migrations/20261120120000_product_media.sql` (**aplicar à mão** antes do deploy; copia a `main_image` atual para a galeria; testada num Postgres 16 local).
- **Perfil do usuário (autenticado):** `GET/PUT /api/user_profiles/me`, `PUT /me/alias`, `PUT /me/document` (CPF criptografado com pgcrypto + hash).
- **Endereços (autenticado):** `GET/POST /api/v1/me/addresses`, `DELETE /{addressId}`, `PUT /{addressId}/set-primary`.
- **Frete:** `POST /api/shipping/calculate` (Melhor Envio).
- **Checkout de visitante:** `POST /api/checkout/express-guest` (Stripe + Melhor Envio).
- **Segurança:** JWT do Supabase validado pelo `issuer-uri`, CORS por variável, chaves do Supabase validadas no boot.
- **Usuários de teste e segurança (ADR-0005, branch `fix/test-users-and-security`):**
  - `POST /api/dev/test-users` (só com `DEV_TOOLS_ENABLED=true` + header `X-Dev-Tools-Token`): cria usuário confirmado pela API admin do Auth (sem e-mail) + perfil com CPF cifrado; campos opcionais, CPF válido gerado se faltar.
  - `cpf_hash` agora é HMAC-SHA256 com `CPF_HASH_PEPPER` (antes SHA-256 puro). Antes do deploy: criar a variável no Railway e rodar o SQL de recálculo dos hashes.
  - Limite por IP (`RateLimitFilter`) em login, refresh, signup, checagens de alias/CPF, reenvio de confirmação, frete, checkout de visitante e dev tools: `429` + `Retry-After`.
  - Checkout de visitante: valida CPF, grava `guest_cpf_encrypted`, hash HMAC, `quantity` obrigatória (1–99), produto inexistente = 404, número do pedido com 8 caracteres aleatórios.
  - `@CrossOrigin("*")` removido dos controllers: vale só o CORS de `CORS_ALLOWED_ORIGINS`.
- **Testes:** 10 classes (signup, disponibilidade, cliente Supabase Auth, propriedades, segurança, mapeamento de entidades, contexto, contrato OpenAPI). `./mvnw -B test` em 2026-11-20: 104 testes, 0 falhas. `EntityMappingTests` confere que as colunas NOT NULL de `user_profiles` no Supabase também são obrigatórias na entidade (o H2 dos testes nasce da entidade).
- **Contrato OpenAPI:** `/v3/api-docs` funciona (springdoc 2.7.0 com Boot 4.1.1), lista os 22 paths e respeita os nomes snake_case; coberto por `OpenApiDocsTests`.
- **Deploy:** Railway via `Dockerfile` (branch `main`).

## Em andamento
- Signup 409/429 (branch `fix/signup-409-429`): causa do 409 era o INSERT de `user_profiles` sem `cpf_encrypted`/`has_cpf_registered` (NOT NULL no banco), mapeado como conflito. O 429 é a cota de e-mails do SMTP padrão do Supabase (1–2/h no projeto todo), gasta por esses cadastros que falhavam. Pendente: SMTP próprio + limite de envio no painel do Supabase.
- Configuração para trabalho com agentes de IA (AGENTS.md, CI, contrato OpenAPI).

## Próximo
- **Contrato OpenAPI:** falta declarar o esquema de auth Bearer (JWT), título/versão da API e `application/json` como tipo de resposta (hoje `*/*`), para o gerador do Flutter. springdoc 2.x é oficialmente para Boot 3: planejar upgrade para 3.x.
- **CI:** workflow de testes em todo PR (`.github/workflows/ci.yml`) — ativar como check obrigatório na branch `main` no GitHub.
- **Processo de migrations:** hoje não existe. Definir (ex.: Supabase CLI com `supabase/migrations` versionado) e registrar em ADR.
- Área do vendedor (`/api/seller/**` está protegida no `SecurityConfig`, mas ainda não há controller) e checkout autenticado (`/api/checkout/**`).

## Pontos de atenção (encontrados no levantamento, ainda não corrigidos)
- Corrigido em `fix/address-set-primary-jwt`: `PUT /api/v1/me/addresses/{id}/set-primary` lia o usuário do header `X-User-Id`; agora usa o JWT e responde 404 para endereço de outro usuário.
- Dev e prod usam o mesmo projeto Supabase: testes de cadastro gastam a cota de e-mail de usuários reais.
- `PGCRYPTO_SECRET_KEY` e `SUPABASE_JWT_SECRET` não têm mais valor padrão no `application.yaml`: sem a variável o boot falha. Conferir no Railway antes do deploy (trocar a chave invalida os CPFs já cifrados).
- Logs do cliente do Supabase Auth mascaram e-mails do corpo da resposta (`SupabaseAuthClient.maskEmails`).
- Funções do pgcrypto ficam no schema `extensions`; as queries do BFF agora usam `extensions.pgp_sym_*` explicitamente.
- `application.yaml` tem valor padrão para `PGCRYPTO_SECRET_KEY` e `SUPABASE_JWT_SECRET`. Se a variável faltar no Railway, o app sobe com uma chave errada em vez de falhar. Ideal: remover o default e validar no boot.
- `SecurityConfig` libera `GET /api/users/check-alias`, mas o endpoint real é `GET /api/user_profiles/users/check-alias` — hoje ele exige login. Confirmar se o app usa esse endpoint deslogado.
- `show-sql: true` e `format_sql: true` também em produção: log muito verboso e pode expor dados de queries.
- CORS não permite `PATCH` (hoje nenhum endpoint usa, mas vale saber).
- `render.yaml` é legado do Render; avaliar remoção (contém o host do banco).
- A pasta `target/` (saída do build, incluindo um jar de 66 MB) está versionada no git: todo build gera diff. Ideal: `git rm -r --cached target` e adicionar `target/` ao `.gitignore`.
- `target/surefire-reports` tem relatório de `TmpLocationTypeProbeTests`, classe que não existe mais (resto de build antigo; some com `./mvnw clean`).
