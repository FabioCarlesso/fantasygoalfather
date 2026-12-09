# Design: Goalfather

> **Status: RASCUNHO (#35).** Identidade, tokens, componentes e fluxos estão propostos aqui. Wireframes e protótipo navegável das 5 telas principais virão em seguida. Tudo depende da aprovação do grupo.

## Identidade

| Item | Proposta |
|---|---|
| **Nome de exibição** | **Goalfather** (o repositório chama `fantasygoalfather`) |
| **Assinatura** | "O fantasy da Garela" |
| **Conceito** | O "padrinho" da liga: elegante, levemente irônico, com cara de clube. Verde de gramado + ouro, fundo escuro como padrão noturno de rodada |
| **Logo** | Escudo verde com um "G" dourado ([logo.svg](logo.svg)), simples e legível em 16 px |
| **Tom de voz** | Resenha entre amigos, direto, com humor ("mitou", "flopou"), sem jargão técnico |

**Originalidade:** o Goalfather **não** reutiliza a marca, o logo, as cores ou o visual do Cartola FC (marcas da Globo). A mecânica é parecida porque é um fantasy de futebol, mas a identidade é própria. Fotos de atletas e escudos de clubes do arquivo de 2026 servem só como placeholder no desenvolvimento.

## Cores

Fonte da verdade: [tokens.json](tokens.json). O CSS é gerado com `python3 docs/design/gerar_tokens.py` → `frontend/src/styles/tokens.css`.

| Token | Claro | Escuro | Uso |
|---|---|---|---|
| `primary` | `#17663F` | `#4CC38A` | Ações principais, navegação ativa, gramado |
| `accent` | `#856208` | `#E3B341` | Capitão, destaques, "mito da rodada", logo |
| `bg` / `surface` | `#F6F5F0` / `#FFFFFF` | `#0E1211` / `#171D1B` | Fundo e cartões |
| `text` / `text-muted` | `#14181A` / `#5B6468` | `#EEF1EC` / `#A3ADA8` | Texto |
| `success` / `warning` / `danger` / `info` | `#1E7A44` / `#8A5A00` / `#B3261E` / `#1F5FAD` | `#57C785` / `#F2B84B` / `#F07167` / `#7AB0F5` | Status, valorização, erros |

**Acessibilidade:** todas as cores de texto e status têm contraste **≥ 4,5:1 (WCAG AA)** sobre `bg` e `surface`, nos dois temas. O menor valor é o `accent` claro, com 5,1:1. Cor nunca é o único sinal: status e variação também têm ícone ou sinal (+/−).

**Status do atleta:** provável → `success`, dúvida → `warning`, suspenso e contundido → `danger`, nulo → `text-muted`.

## Tipografia

| Papel | Fonte | Uso |
|---|---|---|
| Texto | **Inter** | Interface, tabelas, números (`font-variant-numeric: tabular-nums` em pontos e preços) |
| Display | **Bebas Neue** | Pontuação grande, títulos de tela, placar |
| Mono | JetBrains Mono | Painel admin (scouts em grade) |

Escala: `xs 12` · `sm 14` · `md 16` · `lg 18` · `xl 24` · `2xl 32` · `3xl 40` (px).

## Espaçamento, forma e toque

- Espaçamento em múltiplos de 4 px (`space-1` a `space-8`).
- Raios: `sm 6`, `md 10` (cartões), `lg 16` (folhas e modais), `full` (chips e avatares).
- Alvo de toque mínimo de **44 px**. Navegação inferior fixa com área segura (iOS).

## Biblioteca de UI

**Tailwind CSS v4** mapeado sobre os tokens (`@theme`) + componentes próprios. Sem biblioteca de componentes pesada: o app tem poucas telas e uma identidade própria. Se surgir necessidade de componentes acessíveis complexos (diálogo, menu), usar primitives headless (Radix) pontualmente.

## Documentos

- [COMPONENTES.md](COMPONENTES.md): especificação dos componentes base e seus estados
- [FLUXOS.md](FLUXOS.md): fluxos principais e mapa de telas
- Wireframes e protótipo: *próxima etapa da #35*
