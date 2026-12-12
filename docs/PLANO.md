# fantasygoalfather: plano de construção

Fantasy do Brasileirão para o grupo de amigos, substituindo o Cartola FC. A Globo anunciou o fim do Cartola em 09/12/2026.

**Prazo duro:** o Brasileirão 2027 começa em **27/01/2027**. A 1ª rodada fecha o mercado nessa data. Até lá precisamos ter escalação, pontuação e ranking funcionando. O resto pode chegar durante as primeiras rodadas.

## 1. Decisões tomadas

| Tema | Decisão |
|---|---|
| Stack | Spring Boot 3 (Java 21) + PostgreSQL + Flyway, front React + Vite + TypeScript (PWA) |
| Hospedagem | Railway: serviço `backend`, serviço `frontend` (estático) e plugin Postgres |
| Dados 2027 | API-Football. **Atenção:** o plano grátis não cobre a temporada atual (só 2022–2024). Veja a seção 5 |
| MVP | Cartoletas + valorização, capitão, mata-mata, premiação por mês/turno |

## 2. Regras do Cartola 2026 (derivadas dos dados arquivados, com erro zero)

Fontes: `data/cartola/2026/api/atletas/pontuados/*.json` e `api/time/id/*`.

**Pesos dos scouts dos jogadores**

| + | | − | |
|---|---|---|---|
| G gol | 8,0 | GS gol sofrido (GOL) | −1,0 |
| A assistência | 5,0 | CA amarelo | −1,0 |
| FT finalização na trave | 3,0 | CV vermelho | −3,0 |
| FD finalização defendida | 1,2 | GC gol contra | −3,0 |
| FF finalização para fora | 0,8 | PP pênalti perdido | −4,0 |
| FS falta sofrida | 0,5 | PC pênalti cometido | −1,0 |
| PS pênalti sofrido | 1,0 | FC falta cometida | −0,3 |
| DS desarme | 1,5 | I impedimento | −0,1 |
| SG sem sofrer gol (GOL/ZAG/LAT) | 5,0 | | |
| DE defesa (GOL) | 1,3 | | |
| DP defesa de pênalti (GOL) | 7,0 | | |

**Técnico:** `soma dos pontos de todos os jogadores do clube na partida ÷ 11` + `V` (vitória) × 1,0. Bateu exatamente nos 712 casos das rodadas 30–38.

**Capitão:** em 2026 o capitão pontuava **×1,5**, não ×2. Esse valor vira configuração da liga (`multiplicador_capitao`). **O grupo decide: 1,5 (igual ao Cartola) ou 2.**

**Ainda em aberto, a definir pelo grupo:**
- Minutos mínimos para ganhar SG.
- O que acontece com jogo adiado. No Cartola, o atleta não pontua e o preço não muda.
- Reservas por posição: entram no lançamento se o grupo aprovar (#55, docs/REGRAS.md §1.1). Reserva de luxo também (#33, §1.2).

Todas as regras ficam em tabela (`regra_scout`, `config_liga`), não no código.

## 3. Arquitetura

```
fantasygoalfather/
├── backend/          Spring Boot (API REST + jobs agendados)
├── frontend/         React + Vite + TS (PWA, instalável no celular)
├── scripts/          arquivar_cartola.py e utilitários
├── data/             arquivo do Cartola (fora do git, guardar em backup)
└── docs/
```

**Backend, por módulo:**
- `catalogo`: clubes, atletas, partidas e rodadas.
- `ingestao`: interface `ProvedorDados`, com implementações `ApiFootballProvider` e `ManualProvider` (admin).
- `pontuacao`: motor de regras. Recebe scouts e devolve pontos do atleta, do técnico e do time.
- `mercado`: estado da rodada, preços, valorização e status dos atletas.
- `escalacao`: formação, orçamento e capitão. Trava no fechamento do mercado.
- `liga`: pontos corridos, mata-mata e rankings por mês e por turno.
- `conta`: login com Google (OAuth2) ou link mágico por e-mail, e perfil.
- `admin`: corrigir scouts, reprocessar rodada, abrir/fechar mercado manualmente e marcar jogo adiado.

**Jobs (`@Scheduled` + ShedLock):**
- Sincronizar tabela, jogos e elencos (diário).
- Fechar o mercado X min antes do 1º jogo.
- Buscar scouts das partidas encerradas (a cada 15 min durante a rodada).
- Consolidar a rodada: pontos, valorização, rankings e mata-mata.
- Reabrir o mercado.

**Ciclo da rodada:**

```
ABERTO ──(1º jogo − N min)──▶ FECHADO ──(jogos terminam / parciais)──▶ EM_APURACAO
   ▲                                                                        │
   └──────(reabre mercado)◀── CONSOLIDADA ◀──(último jogo + scouts finais)──┘
```

## 4. Modelo de dados (inicial)

- `temporada`, `rodada(numero, status, fechamento_mercado)`
- `clube`, `atleta(posicao, clube, status)`, `atleta_rodada(preco, variacao, media, pontos)`
- `partida(rodada, casa, visitante, placar, data, status, id_externo)`
- `scout_atleta_partida(atleta, partida, codigo, quantidade, origem[API|MANUAL])`
- `regra_scout(codigo, peso, posicoes_aplicaveis)`
- `usuario`, `time(usuario, nome, escudo)`, `time_rodada(pontos, patrimonio, valor_time)`
- `escalacao(time, rodada, esquema, capitao)`, `escalacao_atleta(atleta, preco_compra)`
- `liga(tipo[PONTOS_CORRIDOS|MATA_MATA], config)`, `liga_membro`
- `mata_mata(liga, temporada, rodada_inicial)` e `mata_mata_vaga(liga, posicao, semente, usuario)`: só o sorteio da chave; confrontos e vencedores são calculados das rodadas consolidadas, como o ranking (#29)
- Períodos de premiação (turnos 1–19 e 20–38; meses pelo 1º jogo da rodada) **sem tabela**: saem das rodadas e dos jogos, e o ranking e o pódio de cada um são calculados das rodadas consolidadas, como o ranking geral. A premiação mensal é uma opção em `liga.config` (#28)
- `mapeamento_externo(entidade, id_interno, provedor, id_externo)`, para ligar atletas e clubes à API-Football

## 5. Dados: API-Football e riscos

- **Plano grátis:** 100 req/dia, mas **só temporadas 2022–2024**. Serve para desenvolver e testar (replay da temporada 2024), não para 2027.
- **Produção:** plano pago mais barato (cerca de US$ 19/mês, dividido pelo grupo). Confirmar preço e cobertura da liga 71 (Série A) em api-football.com antes de assinar.
- **Consumo por rodada:** ~10 chamadas `fixtures/players` + polling de status. Cabe com folga.
- **Mapeamento API-Football → scouts:**
  - goals → G
  - assists → A
  - shots.on → FD (menos gols)
  - shots.total − shots.on → FF
  - tackles.total → DS
  - fouls.drawn → FS
  - fouls.committed → FC
  - cards → CA/CV
  - offsides → I
  - goalkeeper saves → DE
  - goals.conceded → GS
  - penalty won/commited/missed/saved → PS/PC/PP/DP
  - GC vem do feed de eventos.
  - SG é calculado (placar + posição + minutos).
  - **FT não existe** e vira FD.
- **Validação:** comparar a pontuação calculada com a pontuação oficial do Cartola em rodadas de 2024. O caRtola tem dados até ~2023, então pode ser preciso usar 2023. Os números não vão bater 100%, porque DS e FS são interpretativos. O objetivo é ficar perto, não idêntico.
- **Plano B:** `ManualProvider`. O admin lança ou corrige scouts numa tela de planilha.

## 6. Valorização

O Cartola nunca publicou a fórmula. Proposta inicial, configurável:

```
variação = k × (pontos_rodada − limiar × preço)      ; capitão não conta
limiar   = 0,45 nas 3 primeiras rodadas; depois compara com a média móvel do atleta
preço    = max(preço_mínimo, preço + clamp(variação, −X, +X))
```

Calibrar `k`, `limiar` e `X` com o histórico de preços por rodada do repositório caRtola (temporadas antigas) e com os preços finais de 2026 arquivados.

Preços iniciais de 2027: usar o preço final de 2026 do arquivo para atletas que continuam. Para os novos, usar uma faixa por posição.

## 7. Cronograma

| Fase | Período | Entregas |
|---|---|---|
| **F0 Fundação** | 10–20/dez | `git init` + GitHub, monorepo, CI (GitHub Actions: build + testes), Railway com Postgres, Flyway, login Google, deploy "hello world" |
| **F1 Dados e pontuação** | 21/dez–5/jan | `ProvedorDados` + API-Football (temporada 2024 no plano grátis), mapeamento de scouts, motor de pontuação com regras em tabela, testes reproduzindo as pontuações do Cartola 2026 do arquivo |
| **F2 Mercado e escalação** | 6–17/jan | Ciclo da rodada, fechamento automático, tela de mercado (filtros por posição/clube/preço/status), escalação com esquema, orçamento e capitão, preços iniciais |
| **F3 Liga e beta** | 18–26/jan | Liga de pontos corridos, ranking da rodada e geral, parciais ao vivo, tela de admin, **replay da temporada 2024 como ensaio**, convite aos amigos, assinatura do plano pago |
| **🚀 Lançamento** | 27/jan | 1ª rodada do Brasileirão 2027 |
| **F4 Pós-lançamento** | fev | Valorização (precisa estar pronta ao fim da 1ª rodada, ou o preço fica congelado na rodada 1), rankings por mês e turno, mata-mata |
| **F5 Extras** | mar+ | Hall da fama com os 10+ anos de histórico do Cartola, estatísticas, notificações push |

**Caminho crítico:** dados da API-Football → pontuação → fechamento de mercado. Se a API atrasar, o `ManualProvider` garante a rodada.

## 8. Próximos passos imediatos

1. `git init` e criação do repositório no GitHub (`data/` no `.gitignore` e backup separado).
2. Criar conta na API-Football (grátis) e validar `fixtures/players` da Série A 2024.
3. O grupo decide: capitão ×1,5 ou ×2, minutos para SG e premiações (mês/turno/mata-mata).
4. Quebrar as fases F0–F3 em issues.
