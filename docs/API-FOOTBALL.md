# API-Football: fonte de dados dos scouts

> **Status do spike (#6): parcial.** O mapeamento e o script de validação estão prontos. Falta rodar com a chave real para confirmar campos, cobertura e plano pago (veja o checklist no fim).

## Acesso

- **Base URL:** `https://v3.football.api-sports.io`
- **Autenticação:** header `x-apisports-key: <API_FOOTBALL_KEY>`. A chave fica em *dashboard.api-football.com → Profile → My Access*.
- **Segredo:** a chave vai no `.env` da raiz (ignorado pelo git; veja `.env.example`) e, em produção, nas variáveis do Railway.
- **Série A:** `league=71`.

## Planos

| Plano | Requisições | Temporadas | Uso no projeto |
|---|---|---|---|
| Free | 100/dia | **só 2022–2024** (fontes de 2026; confirmar no dashboard) | Desenvolvimento, testes e replay da temporada 2024 (#26) |
| Pago mais barato | a confirmar | inclui a temporada atual | Produção a partir de 2027 (#27) |

Uma rodada consome cerca de 10 partidas × 2 chamadas (`fixtures/players` + `fixtures/events`) por ciclo de apuração. Com polling a cada 15 min, só nas partidas encerradas ou em andamento, cabe com folga num plano pago básico.

## Endpoints usados

| Endpoint | Para quê | Issue |
|---|---|---|
| `GET /status` | Plano e consumo do dia | #12 (alertas de cota) |
| `GET /leagues?id=71` | Temporadas e cobertura (`coverage`) | #13 |
| `GET /teams?league=71&season=S` | Clubes | #13 |
| `GET /players/squads?team=T` | Elencos | #13 |
| `GET /fixtures?league=71&season=S` | Tabela, datas, status e placar (`round=Regular Season - N`) | #13 |
| `GET /fixtures/players?fixture=F` | Estatísticas por jogador na partida | #16 |
| `GET /fixtures/events?fixture=F` | Gols (incluindo contra), cartões e substituições | #16 |

## Mapeamento para os scouts do Cartola

Campos de `fixtures/players → response[].players[].statistics[0]`:

| Scout | Pontos | Origem na API-Football | Observação |
|---|---|---|---|
| G | +8,0 | `goals.total` | |
| A | +5,0 | `goals.assists` | |
| FT | +3,0 | **não existe** | Entra como FD (finalização defendida) |
| FD | +1,2 | `shots.on − goals.total` | Chutes no gol que não viraram gol |
| FF | +0,8 | `shots.total − shots.on` | Inclui bloqueados e na trave |
| FS | +0,5 | `fouls.drawn` | |
| PS | +1,0 | `penalty.won` | |
| DS | +1,5 | `tackles.total` | Critério diferente do Cartola: maior fonte de divergência |
| SG | +5,0 | calculado | GOL/ZAG/LAT (`games.position` G ou D) com minutos ≥ mínimo (#5) e 0 gols sofridos pelo time |
| DE | +1,3 | `goals.saves` | Só goleiro |
| DP | +7,0 | `penalty.saved` | Só goleiro |
| GS | −1,0 | `goals.conceded` | Só goleiro |
| CA | −1,0 | `cards.yellow` | |
| CV | −3,0 | `cards.red` | Segundo amarelo também vem como red |
| GC | −3,0 | `fixtures/events`: `type=Goal`, `detail=Own Goal` | |
| PP | −4,0 | `penalty.missed` | Confirmar se inclui pênalti defendido |
| PC | −1,0 | `penalty.commited` | Grafia da API: "commited" |
| FC | −0,3 | `fouls.committed` | |
| I | −0,1 | `offsides` | |
| V (técnico) | +1,0 | placar da partida | Calculado |

**Posição:** a API só distingue G/D/M/F. As posições do jogo (LAT vs ZAG, por exemplo) vêm do nosso cadastro: preço inicial do arquivo do Cartola (#15) e classificação manual dos novos.

**Entrou em campo:** `games.minutes > 0`.

A implementação de referência da conversão está em `scripts/spike_api_football.py` (`para_scouts`). Ela vira o conversor do backend em #16.

## Como validar

```bash
cp .env.example .env    # preencha API_FOOTBALL_KEY
python3 scripts/spike_api_football.py --temporada 2024 --partidas 3
```

O script mostra o plano e o consumo do dia, confirma a cobertura da Série A, imprime os scouts convertidos de cada jogador e salva as respostas em `data/api-football/2024/`. Essas respostas servem de fixtures de teste para #13 e #16.

## Checklist para fechar o spike

- [ ] Rodar o script com a chave real e confirmar que os campos acima existem com esses nomes
- [ ] Confirmar no dashboard as temporadas do plano grátis
- [ ] Confirmar `penalty.missed` vs `penalty.saved` num jogo com pênalti perdido
- [ ] Copiar 3 partidas para `backend/src/test/resources/api-football/` como fixtures
- [ ] Confirmar preço e cobertura de 2027 no plano pago mais barato e registrar aqui
