# ADR-0007: Título e subtítulo nos banners da home

- **Status:** Proposta
- **Data:** 2026-12-04
- **Autor(es):** agente (revisão: Thyago)

## Contexto
O app vai mostrar no carrossel da home um banner que convida a abrir uma loja, com filtro escuro sobre a imagem e título e subtítulo no topo esquerdo. O texto precisa vir do banco, como o resto do banner (`home_banners`, ADR-0002), para ser trocado ou desligado sem lançar versão do app. Hoje a tabela só tem imagem, texto alternativo e destino.

## Decisão
- Migration `supabase/migrations/20261204150000_home_banners_title_subtitle.sql`: colunas opcionais `title` (1 a 60 caracteres) e `subtitle` (1 a 80), e a regra de que não há subtítulo sem título.
- `HomeBannerEntity` e `HomeBannerDTO` ganham `title` e `subtitle`, nulos quando vazios. `GET /api/home/banners` continua igual para quem não usa os campos novos.
- Banner com `title` é desenhado pelo app com filtro escuro e texto; sem `title`, só a imagem, como hoje.
- O destino "loja do usuário, ou cadastro de loja se ele não tiver" usa a rota interna reservada `/minha-loja` em `internal_route`, interpretada pelo app. Não há coluna nova para isso.

## Alternativas consideradas
| Alternativa | Prós | Contras |
|---|---|---|
| Colunas `title`/`subtitle` (escolhida) | Texto editável sem release; contrato só ganha campos opcionais | Precisa de migration antes do deploy do BFF |
| Texto embutido na imagem | Nada no banco | Não escala por tamanho de tela, sem acessibilidade, troca exige nova arte |
| Banner fixo no app | Funciona sem rede | Trocar ou desligar exige release |

## Consequências
- O que melhora: banners com chamada em texto, editáveis no banco.
- O que piora ou vira risco: **a migration precisa ser aplicada ANTES do deploy do BFF**. Sem as colunas, o BFF novo falha ao ler `home_banners` e o carrossel some.
- Impacto no app Flutter / contrato OpenAPI: `HomeBannerDTO` ganha `title` e `subtitle` (nullable); o client gerado precisa ser regenerado.
- Impacto em segurança e secrets: nenhum.
- O que precisa ser feito depois: subir a imagem no bucket `home-banners` e inserir o banner da loja (`internal_route = '/minha-loja'`).

## Explicação simples
Cada banner da home agora pode ter um título e um subtítulo guardados no banco. O app escurece a imagem e escreve esse texto por cima. Como as colunas novas precisam existir antes do BFF novo subir, a ordem é: aplicar a migration no Supabase e só depois fazer o deploy no Railway.
