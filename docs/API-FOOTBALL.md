# API-Football: fonte de dados dos scouts

> **Status do spike (#6):** validado com a chave real em 09/12/2026 (plano Free). Falta só confirmar o plano pago para 2027 (checklist no fim).

## Acesso

- **Base URL:** `https://v3.football.api-sports.io`
- **Autenticação:** header `x-apisports-key: <API_FOOTBALL_KEY>`. A chave fica em *dashboard.api-football.com → Profile → My Access*.
- **Segredo:** a chave vai no `.env` da raiz (ignorado pelo git; veja `.env.example`) e, em produção, nas variáveis do Railway.
- **Série A:** `league=71`.

## Planos

| Plano | Requisições | Temporadas | Uso no projeto |
|---|---|---|---|
| Free | **100/dia** e **~10/min** (429 ao estourar), **sem** o parâmetro `ids` (lote) | **só 2022–2024** ✅ confirmado: *"Free plans do not have access to this season, try from 2022 to 2024"* | Desenvolvimento, testes e replay da temporada 2024 (#26) |
| Pago mais barato | a confirmar | inclui a temporada atual | Produção a partir de 2027 (#27) |

Uma rodada consome cerca de 10 partidas × 2 chamadas (`fixtures/players` + `fixtures/events`) por ciclo de apuração. Com polling a cada 15 min, só nas partidas encerradas ou em andamento, cabe com folga num plano pago básico.

## Estratégia de cache e cota

A cota é **por conta**: dev, testes e produção dividem os mesmos 100 req/dia do plano grátis (ou a cota do plano pago). Regra geral: **a API é consultada uma única vez por dado; tudo depois sai do cache.**

### Números medidos no spike (plano Free)

| Fato | Valor |
|---|---|
| Uma partida completa (`fixtures/players` + `fixtures/events`) | 2 requisições |
| Tabela da temporada inteira (`/fixtures?league=71&season=S`, 380 jogos) | **1 requisição** |
| Lote de partidas (`/fixtures?ids=a-b-c`, até 20) | ❌ indisponível no Free (confirmar no pago) |
| Limite por minuto | ~10. O cliente espera 7 s entre chamadas |
| `/status` | Não consome a cota diária; serve para medir o consumo |

### Camadas

1. **Cache bruto persistente (fonte da verdade).** Toda resposta 2xx sem `errors` é gravada sem alteração: tabela `api_resposta(endpoint, parametros, corpo jsonb, buscado_em)` no backend e `data/api-football/` nos scripts. O conversor de scouts lê **sempre do cache**. Reprocessar uma rodada, mudar um peso ou corrigir o mapeamento **não gasta requisição**. Respostas com erro nunca são cacheadas.
2. **Validade por tipo de dado.**

   | Dado | Quando buscar de novo |
   |---|---|
   | Liga e clubes | 1× por temporada |
   | Tabela da temporada (1 chamada) | 1× por dia (datas e status de jogos mudam) |
   | Elencos (`players/squads`, 1 por clube) | 1× por semana; diário só em janela de transferência |
   | Desfalques (`injuries`, 1 para a liga) | 1× por rodada, na abertura do mercado (validade de 20 h) |
   | Estatísticas de partida **encerrada** | Uma vez ~2 h após o fim e uma confirmação no dia seguinte; depois é **imutável** |
   | Estatísticas de partida **em andamento** (parciais, #25) | A cada 15 min, só para jogos em andamento; só em produção, com plano pago |
3. **Economia nos eventos.** `fixtures/events` só é necessário para gol contra (GC). Só se busca eventos quando `placar do time > soma de goals.total dos jogadores do time`, o que indica gol contra a favor. Isso corta ~90% das chamadas de eventos.
4. **Guarda de cota (`QuotaGuard`, #12/#13).**
   - Contador diário persistido no banco, conferido com `/status`.
   - Reserva para jobs críticos (consolidação da rodada).
   - Intervalo mínimo entre chamadas (7 s no Free).
   - Fila com prioridade: consolidação > parciais > sincronização > backfill.
   - Ao atingir a reserva, o job adia o restante para o dia seguinte e alerta (#12), sem falhar.
5. **Um único consumidor da chave.**
   - Na temporada, só **produção** consulta a API.
   - Dev e testes usam o cache: fixtures JSON versionadas nos testes (sem rede), e um dump do cache bruto para desenvolvimento e replay.
   - O dump fica guardado no repositório privado `fantasygoalfather-dados`. Ninguém baixa a mesma coisa duas vezes.

### Orçamento para o replay de 2024 (#26) no plano Free

| Escopo | Requisições | Dias de cota (90/dia) |
|---|---|---|
| Tabela da temporada | 1 | — |
| 10 rodadas (100 partidas) com eventos só quando há gol contra | ~100 + ~10 | ~2 dias |
| Temporada inteira (380 partidas) | ~380 + ~40 | ~5 dias |

Recomendação: começar o backfill em segundo plano assim que #13 e #16 estiverem prontos, com 80 requisições/dia e reserva de 20.

### Parciais e jogos em andamento (#25)

Apurar partidas em andamento foi avaliado e **não** implementado: as parciais só contam jogos encerrados.

- **Cota:** com o ciclo de 15 min, seriam cerca de 80 requisições de `fixtures/players` mais 30 de status por
  rodada (estimativa). Passa do limite do plano Free (100/dia com reserva de 20); só cabe num plano pago, ainda
  não confirmado (ver o checklist no fim).
- **Segurança:** a resposta do meio do jogo entraria no mesmo cache bruto (`api_resposta`) que o reprocessamento
  trata como definitivo, e a rodada poderia consolidar com scouts incompletos. Seria preciso separar o cache
  provisório do definitivo antes.

## Endpoints usados

| Endpoint | Para quê | Issue |
|---|---|---|
| `GET /status` | Plano e consumo do dia | #12 (alertas de cota) |
| `GET /leagues?id=71` | Temporadas e cobertura (`coverage`) | #13 |
| `GET /teams?league=71&season=S` | Clubes | #13 |
| `GET /players/squads?team=T` | Elencos | #13 |
| `GET /fixtures?league=71&season=S` | Tabela, datas, status e placar (`round=Regular Season - N`) | #13 |
| `GET /injuries?league=71&season=S` | Desfalques da liga (lesão e suspensão) por partida: contundidos do mercado, 1× por rodada na abertura (cache de 20 h) | #17 |
| `GET /fixtures?league=71&season=S&round=Regular Season - N` | Status, data e placar das partidas de uma rodada durante a apuração, só quando alguma já devia ter terminado (cache de 1 h) | #18 |
| `GET /fixtures/players?fixture=F` | Estatísticas por jogador na partida | #16 |
| `GET /fixtures/events?fixture=F` | Gols (incluindo contra), cartões e substituições | #16 |

## Mapeamento para os scouts do Cartola

Campos de `fixtures/players → response[].players[].statistics[0]`:

| Scout | Pontos | Origem na API-Football | Observação |
|---|---|---|---|
| G | +8,0 | `goals.total` | |
| A | +5,0 | `goals.assists` | |
| FT | +3,0 | **não existe** | A trave não conta como chute no gol na API: sai como FF ou nem aparece ([validação](#validação-contra-o-cartola-2024)) |
| FD | +1,2 | `shots.on − goals.total` | Chutes no gol que não viraram gol |
| FF | +0,8 | `shots.total − shots.on` | Inclui bloqueados e na trave |
| FS | +0,5 | `fouls.drawn` | |
| PS | +1,0 | `penalty.won` | |
| DS | +1,5 | `tackles.total` | Critério diferente do Cartola: ~80% do erro na [validação](#validação-contra-o-cartola-2024) |
| SG | +5,0 | calculado | GOL/ZAG/LAT **do nosso catálogo** (a API só diz G ou D) que entrou, com minutos ≥ mínimo (`config_jogo.minutos_minimos_sg`) e 0 gols sofridos pelo time (placar da partida) |
| DE | +1,3 | `goals.saves` | Só goleiro |
| DP | +7,0 | `penalty.saved` | Só goleiro |
| GS | −1,0 | `goals.conceded` | Só goleiro |
| CA | −1,0 | `cards.yellow` | |
| CV | −3,0 | `cards.red` | Segundo amarelo vem como `yellow=2, red=1`; o Cartola dá só CV ([proposta](#validação-contra-o-cartola-2024)) |
| GC | −3,0 | `fixtures/events`: `type=Goal`, `detail=Own Goal` | |
| PP | −4,0 | `penalty.missed` | Inclui o pênalti defendido, como no Cartola (Hulk × Mycael, r38 de 2024: PP 1 e DP 1 nas duas fontes) |
| PC | −1,0 | `penalty.commited` | Grafia da API: "commited" |
| FC | −0,3 | `fouls.committed` | |
| I | −0,1 | `offsides` | |
| V (técnico) | +1,0 | placar da partida | Calculado na pontuação da rodada (#18): técnicos não vêm em `fixtures/players` nem nos elencos |

**Posição:** a API só distingue G/D/M/F. As posições do jogo (LAT vs ZAG, por exemplo) vêm do nosso cadastro: preço inicial do arquivo do Cartola (#15) e classificação manual dos novos.

**Entrou em campo:** `games.minutes > 0`.

A implementação de referência da conversão está em `scripts/spike_api_football.py` (`para_scouts`). No backend, o conversor é `ingestao.scouts.ConversorScouts` (#16), testado contra a saída do spike nas 3 partidas das fixtures.

## Como validar

```bash
cp .env.example .env    # preencha API_FOOTBALL_KEY
python3 scripts/spike_api_football.py --temporada 2024 --partidas 3
```

O script mostra o plano e o consumo do dia, confirma a cobertura da Série A, imprime os scouts convertidos de cada jogador e salva as respostas em `data/api-football/2024/`. Essas respostas servem de fixtures de teste para #13 e #16.

## Validação contra o Cartola 2024

Relatório completo: [VALIDACAO-PONTUACAO.md](VALIDACAO-PONTUACAO.md) (#20), gerado por `scripts/validar_pontuacao.py`.
Amostra: rodadas 1, 20 e 38 de 2024 (30 partidas, 958 atletas × rodada), nos dois lados com os pesos de REGRAS.md.

**Resultado:** erro médio absoluto de 1,06 pt por atleta e rodada, viés de +0,13 (a API pontua um pouco mais);
54% dos atletas a até ±1 pt, 95% a até ±3 pts. Com o DS do Cartola no lugar do da API, o erro cai para 0,20.

| Causa | Evidência | Efeito | Proposta | Tipo |
|---|---|---|---|---|
| **DS**: critério de desarme diferente | API 984 × Cartola 870 (+13%; laterais +25%); contagem igual em só 54% dos atletas, erro para os dois lados. Somar interceptações, bloqueios ou duelos ganhos piora | ~80% do erro; viés +0,18 pt/atleta | Manter `tackles.total` (é o melhor campo). Avisar o grupo de que o DS vai divergir do Cartola. Se o grupo quiser neutralizar o viés, o peso equivalente seria ~1,33 (1,5 × 870/984), mas isso é **mudança de regra** (#5), fora desta issue | Regra (grupo) |
| **Partida incompleta na API** | 4 de 30 partidas (3 na rodada 1) vêm sem cartões, com `goals.conceded` = 0 nos goleiros e sem parte das assistências, com o placar certo | 24 de 25 CA faltando, todos os 12 GS faltando, 1 CV e 2 A | No conversor/ingestão (#16): marcar a partida como incompleta quando a soma de `goals.conceded` dos goleiros ≠ placar do adversário; aí buscar `fixtures/events` (1 requisição) e tirar CA/CV (`type=Card`) e A (`assist` do gol) dos eventos, e GS do placar/eventos com as substituições do goleiro; avisar o ADMIN | Mapeamento |
| **Vermelho por 2º amarelo** | API `yellow=2, red=1`; Cartola só CV (4 casos). Amarelo + vermelho direto (`yellow=1, red=1`) dá CA+CV nas duas | −2 pts indevidos por caso | No conversor: se `red ≥ 1` e `yellow ≥ 2`, CA = `yellow − 2` | Mapeamento |
| **FT** inexistente | 20 FT no Cartola; G+FD do Cartola (255) ≈ chutes no gol da API (254): a trave vira FF ou some | −0,06 pt/atleta (ATA −0,10) | Sem fonte na API. Aceitar e documentar ao grupo; remover FT da regra é decisão do grupo | Regra (grupo) |
| DE | 179 × 180, sem viés; diferença de ±1 em 24% dos goleiros | ruído pequeno | Manter `goals.saves` | — |
| SG | 100% igual com 1 minuto mínimo | — | Confirma "1 minuto" como o critério do Cartola (decisão pendente em REGRAS.md) | — |
| FS, FC, I, PS, PC, PP, G | 97–100% iguais | — | Manter | — |

Nenhum gol contra na amostra: o GC por `fixtures/events` ainda não foi conferido contra o Cartola.

## Checklist para fechar o spike

- [x] Rodar o script com a chave real e confirmar os campos. Todos os campos do mapeamento existem com esses nomes, incluindo `penalty.commited`
- [x] Confirmar as temporadas do plano grátis: 2022–2024; a temporada atual é negada
- [x] Medir custo e limites: 2 req por partida, 1 req para a tabela inteira, ~10 req/min, sem `ids` no Free
- [x] Confirmar `penalty.missed` vs `penalty.saved` num jogo com pênalti perdido: o defendido conta nos dois (1 caso na [validação](#validação-contra-o-cartola-2024))
- [x] Copiar 3 partidas para `backend/src/test/resources/api-football/` como fixtures (na #13/#16). A #13 copiou a tabela da rodada 1 (`fixtures_71_2024.json`) e criou clubes e elencos; a #16 copiou `fixtures/players` e `fixtures/events` de 1180355, 1180358 e 1180364 (nenhuma tem gol contra nem pênalti: esses casos são testados com dados ajustados)
- [ ] Confirmar no plano pago mais barato: preço, temporada 2027, limite diário e por minuto, suporte a `ids` (lote)
