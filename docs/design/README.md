# Design: Goalfather

> **Status: RASCUNHO (#35).** Identidade, tokens, componentes, fluxos e **protótipo navegável** prontos para avaliação do grupo.

## Protótipo navegável

**HTML puro, celular e web:** [prototipo/index.html](prototipo/index.html). Basta abrir o arquivo no navegador, sem instalar nada. Com menos de 900 px de largura aparece o layout de celular (navegação inferior); acima disso, o layout web (menu lateral, mercado em tabela ao lado do campo, parciais com legenda de scouts). Parâmetros opcionais: `?tela=mercado&cenario=montando&tema=claro` (cenários: `vazio`, `montando`, `completo`, `salvo`).

**Canvas (celular, com exportação em PDF):**

**[Abrir o protótipo](https://claude.ai/artifact/XjzjNbWRvAwcV1muDFRiXj)** (celular, 390×844). O link é privado até ser compartilhado pelo dono.

- 5 telas: **Início, Mercado, Escalação, Parciais e Liga**, numa única prancheta interativa para que o time montado no Mercado apareça no campo e nas Parciais.
- Usa dados reais de 2026: preço, média, variação e scouts dos atletas; a escalação real do Timão NUTS na rodada 38 (76,21 pts com capitão ×1,5); o ranking real da Garela.
- Sem fotos ou escudos da Globo: só iniciais e siglas dos clubes.
- Tema claro e escuro (botão *Tweaks*).
- O fonte fica em [prototipo/Main.dc.html](prototipo/Main.dc.html), como referência para a implementação (#21, #24, #25).

**Roteiro de teste com o grupo:**
1. Início → *Montar meu time*.
2. Toque num espaço vazio do campo: o Mercado abre filtrado pela posição, só com atletas prováveis que você pode escalar (saldo, posição e preço do reserva). "Mostrar todos", no fim da lista, mostra também os bloqueados, com o motivo.
3. Escale com **+**. Saldo e motivos de bloqueio (posição completa, faltam C$) atualizam na hora. Atleta indisponível pode ser escalado, com aviso de que pontua 0 se não jogar.
4. Toque num jogador no campo para abrir as ações rápidas: tornar capitão (×1,5), remover ou trocar. Depois salve. Meta: **time completo em menos de 2 min**.
5. Parciais: toque num atleta para ver os scouts. Liga: alterne Geral e Rodada.

Anote o que confundiu, demorou ou faltou e registre como comentário na #35.

**Versão em PDF:** a página *Telas (PDF)* do canvas tem 7 pranchetas fixas: capa, Início, Mercado, Escalação montando, Escalação pronta, Parciais e Liga. Em **Share › Export**, a opção *All artboards* (.pdf) gera um PDF com uma página por tela, bom para mandar no WhatsApp.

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

## Imagem de compartilhamento

O link do app mostra uma prévia (WhatsApp, Telegram) com a imagem [`frontend/public/og.png`](../../frontend/public/og.png), 1200×630, fundo escuro com o escudo e o nome. O fonte é [og/og.html](og/og.html); para gerar de novo, rode `docs/design/og/gerar_og.sh` (Chrome headless + Pillow, com as fontes do `frontend/node_modules`). As tags `og:*` ficam em `frontend/index.html`, com a URL absoluta do domínio de produção.

## Documentos

- [COMPONENTES.md](COMPONENTES.md): especificação dos componentes base e seus estados
- [FLUXOS.md](FLUXOS.md): fluxos principais e mapa de telas
- [prototipo/](prototipo/Main.dc.html): fonte do protótipo navegável (formato Design Component). Os wireframes de baixa fidelidade foram substituídos pelo protótipo, mais útil para o teste no celular.
