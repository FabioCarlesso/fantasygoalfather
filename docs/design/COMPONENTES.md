# Componentes base

Especificação para implementação no `frontend/`. Todos usam só os tokens (nada de cor ou espaçamento fixo).

## Card de atleta (`AtletaCard`)

Usado no mercado, na escalação e nas parciais.

```
┌───────────────────────────────────────────────┐
│ (foto)  Nome do Atleta          [● Provável]  │
│ 48px    ESC · MEI · vs ADV (casa)             │
│         C$ 12,34   ▲ +0,56   méd 5,4   últ 7,2│
│                                   [ + ]       │
└───────────────────────────────────────────────┘
```

| Estado | Visual |
|---|---|
| Padrão | `surface`, borda `border` |
| Escalado | Borda `primary` 2 px, botão vira "−" |
| Sem saldo | Preço em `danger`, botão desabilitado com motivo ("faltam C$ 2,10") |
| Indisponível (suspenso, contundido, nulo) | Opacidade 60%, badge de status e aviso em `warning` ("pontua 0 se não jogar"). Botão **habilitado**: escalar é permitido |
| Mercado fechado | Sem botão; mostra pontuação parcial no lugar do preço |
| Carregando | Esqueleto com a mesma altura |

## Campo (`Campo`) e slot (`SlotCampo`)

- Campo vertical em `pitch`, com linhas em `pitch-line`. Slots posicionados pelo esquema (ex.: 4-3-3).
- Técnico fora do campo, abaixo.

| Estado do slot | Visual |
|---|---|
| Vazio | Círculo tracejado + sigla da posição (GOL, LAT...). Toque abre o mercado filtrado pela posição |
| Preenchido | Foto ou escudo, apelido abreviado, preço (mercado aberto) ou pontos (parciais) |
| Capitão | Anel `accent` + selo "C" |
| Erro de validação | Anel `danger` + mensagem abaixo do campo |

## Badge de status (`StatusBadge`)

Ponto colorido + texto: Provável, Dúvida, Suspenso, Contundido, Nulo. Cores via `--status-*`.

## Chip de scout (`ScoutChip`)

Sigla + quantidade (`DS 3`), com fundo `success` (positivo) ou `danger` (negativo) em baixa opacidade. Um toque mostra a descrição e os pontos ("Desarme · +1,5 cada").

## Linha de ranking (`RankingLinha`)

Posição · escudo do time · nome do time / cartoleiro · pontos (Bebas, tabular) · variação de posição (▲▼). A linha do usuário logado fica destacada com `surface-2` e borda `primary`.

## Barra de cartoletas (`SaldoCartoletas`)

`Patrimônio C$ 112,40 · Time C$ 98,10 · Saldo C$ 14,30`. O saldo negativo fica em `danger` e bloqueia o salvar.

## Contagem regressiva (`ContagemFechamento`)

"Mercado fecha em 2d 04:12:09". Fica em `warning` quando faltam menos de 2 h e em `danger` quando falta menos de 15 min. Com o mercado fechado, mostra "Mercado fechado · rodada em andamento".

## Navegação inferior (`NavInferior`)

4 itens: Início, Mercado, Escalação, Liga. Ícone + rótulo; ativo em `primary`; alvo de 44 px; respeita `safe-area-inset-bottom`.

## Estados de tela

| Estado | Padrão |
|---|---|
| Vazio | Ilustração simples + frase + ação ("Você ainda não escalou. [Escalar agora]") |
| Carregando | Esqueletos com o mesmo layout da tela final |
| Erro | Mensagem em linguagem simples + "Tentar de novo"; detalhes técnicos só no console |
| Offline (PWA) | Faixa no topo: "Sem conexão: mostrando dados salvos" |
