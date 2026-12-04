# ADR-0006: Busca de produtos sem diferenciar acentos

- **Status:** Proposta
- **Data:** 2026-12-04
- **Autor(es):** agente backend (revisão: Thyago)

## Contexto
A busca por nome (`GET /api/products?name=`) e as sugestões (`GET /api/products/suggestions?q=`) comparavam só sem diferenciar maiúsculas. Quem digita "ceramica" não achava "Vaso de Cerâmica", e no celular é comum digitar sem acento. No Supabase a extensão `unaccent` está disponível, mas não instalada. O catálogo ainda é pequeno e o BFF filtra com `LIKE '%termo%'`, sem índice.

## Decisão
- Migration `supabase/migrations/20261204120000_search_unaccent.sql`: instala `unaccent` no schema `extensions` e cria `public.f_unaccent(text)` (`IMMUTABLE`, `STRICT`, `PARALLEL SAFE`, `search_path = ''`, dicionário explícito). Execute revogado de `public`, `anon` e `authenticated`, como nas outras funções; o BFF conecta como `postgres`, dono da função.
- Filtro `name` do `ProductSpecifications` e `findNameSuggestions` (produto, subcategoria, categoria) comparam `f_unaccent(lower(coluna))` com `f_unaccent(lower(padrão))`. O "começa com" da ordenação usa a mesma comparação. O escape de `%`/`_` das sugestões continua.
- `ProductSuggestionService` deduplica e ordena ignorando acentos (`Normalizer` NFD sem marcas + `Collator` pt-BR `PRIMARY`), mantendo a primeira grafia encontrada. A resposta traz sempre a grafia original do banco.
- Testes (H2): `f_unaccent` vira um alias Java (`H2Functions.unaccent`) criado por `src/test/resources/db/h2-functions.sql` via `spring.sql.init` só no perfil `test`.

## Alternativas consideradas
| Alternativa | Prós | Contras |
|---|---|---|
| `f_unaccent` na query (escolhida) | Sem mudança de tabela; uma migration pequena; pronta para índice depois (função `IMMUTABLE`) | Continua varrendo a tabela (`LIKE '%x%'`); BFF depende da função existir |
| Coluna normalizada (`name_search` gerada ou mantida por trigger) | Query simples, indexável | Mexe em `products`, `categories`, `subcategories`; mais migration e risco; trigger/coluna para manter |
| `pg_trgm` + índice GIN em `f_unaccent(lower(name))` | `LIKE '%x%'` rápido e base para busca aproximada | Exige outra extensão e índices; desnecessário com o volume atual |
| Normalizar só em Java | Nada no banco | Teria que trazer a tabela para filtrar em memória (proibido) |

## Consequências
- O que melhora: "ceramica", "CERÂMICA" e "cerâmica" acham os mesmos produtos e sugestões; sem repetidos por acento.
- O que piora ou vira risco: **a migration precisa ser aplicada ANTES do deploy do BFF**. Sem `public.f_unaccent`, `GET /api/products?name=` e `GET /api/products/suggestions` respondem 500 (a listagem sem `name` não é afetada).
- Impacto no app Flutter / contrato OpenAPI: nenhum. Mesmos paths, parâmetros, campos e status.
- Impacto em segurança e secrets: nenhum secret novo. A função não fica exposta em `/rest/v1/rpc`.
- O que precisa ser feito depois: se a busca ficar lenta, índice `pg_trgm` GIN sobre `public.f_unaccent(lower(name))`.

## Explicação simples
O banco agora tem uma função que tira os acentos de um texto ("Cerâmica" vira "Ceramica"). Na busca, o BFF passa tanto o nome do produto quanto o que a pessoa digitou por essa função antes de comparar. Assim, com ou sem acento, o resultado é o mesmo, mas o app continua recebendo o nome escrito do jeito certo.

Como o BFF passa a chamar essa função, ela tem que existir no banco antes de o BFF novo subir. Por isso a ordem é: aplicar a migration no Supabase e só depois fazer o deploy no Railway.
