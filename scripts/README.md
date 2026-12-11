# Arquivo da API do Cartola FC

`arquivar_cartola.py` salva tudo o que a API pública do Cartola (`api.cartola.globo.com`) expõe,
antes do desligamento do jogo. Só usa a biblioteca padrão do Python (3.8+).

```bash
# 1. Descobrir o time_id dos times do grupo
python3 scripts/arquivar_cartola.py --buscar-time "Nome do Time" "Outro Time"

# 2. Arquivar a temporada inteira + histórico dos times + imagens
python3 scripts/arquivar_cartola.py --times 123456 789012 --imagens
```

O script é retomável: se cair no meio, rode de novo e ele pula o que já baixou (`--forcar` baixa tudo de novo).

## O que é salvo (`data/cartola/<temporada>/`)

| Pasta/arquivo | Conteúdo |
|---|---|
| `api/` | JSON bruto de cada endpoint, na mesma estrutura de caminho da API |
| `api/atletas/pontuados/{r}.json` | scouts e pontuação de cada atleta na rodada `r` |
| `api/partidas/{r}.json` | jogos e placares da rodada |
| `api/time/id/{id}/{r}.json` | escalação, capitão, pontos e patrimônio do time na rodada |
| `csv/scouts_por_rodada.csv` | uma linha por atleta/rodada, uma coluna por scout |
| `csv/partidas.csv`, `csv/clubes.csv` | jogos e clubes |
| `csv/atletas_fim_temporada.csv` | preço, média, variação e scouts acumulados no fim da temporada |
| `csv/times_por_rodada.csv`, `csv/escalacoes.csv` | histórico dos times passados em `--times` |
| `imagens/` | escudos dos clubes, fotos dos atletas e escudos dos times (com `--imagens`) |
| `manifesto.json` | URL, status HTTP, tamanho, sha256 e data de cada arquivo, além dos erros |

## Pesos dos scouts em 2026

Esses pesos reproduzem `pontuacao` exatamente em todas as linhas das rodadas 30 a 38:

G +8 · A +5 · FT +3 · FD +1,2 · FF +0,8 · FS +0,5 · PS +1 · DS +1,5 · SG +5 · DE +1,3 · DP +7 ·
GS −1 · CA −1 · CV −3 · GC −3 · PP −4 · PC −1 · FC −0,3 · I −0,1

## Times da liga #Garela_afc (2026)

Os 15 times da liga (lista em [cartola-garela-afc](https://github.com/FabioCarlesso/cartola-garela-afc)) foram localizados no Cartola e arquivados com:

```bash
python3 scripts/arquivar_cartola.py --imagens --times \
  49660 3987967 54438 14569802 1221 624330 291564 206180 1205515 482102 131205 1338171 523529 97289 13623779
```

## Backup

O arquivo completo (`data/cartola/2026`, ~44 MB) está guardado em dois lugares fora do git deste repositório, que é público:

1. Máquina local de desenvolvimento: `data/cartola/2026`.
2. Repositório **privado** [`FabioCarlesso/fantasygoalfather-dados`](https://github.com/FabioCarlesso/fantasygoalfather-dados), release `cartola-2026` (`cartola-2026-arquivo.tar.gz` + `SHA256SUMS`).

Para restaurar:

```bash
gh release download cartola-2026 -R FabioCarlesso/fantasygoalfather-dados
sha256sum -c SHA256SUMS
tar -xzf cartola-2026-arquivo.tar.gz -C data/
```

O `manifesto.json` registra 126 "erros", todos de escudos que não existem no servidor (clubes fora da Série A). É esperado.

# Validação da pontuação: API-Football × Cartola (#20)

`validar_pontuacao.py` compara, por atleta e rodada, a pontuação calculada com os dados da API-Football com a do
Cartola numa temporada passada (2024). O resultado fica em [docs/VALIDACAO-PONTUACAO.md](../docs/VALIDACAO-PONTUACAO.md).
Só usa a biblioteca padrão (3.8+) e reaproveita o cliente e o `para_scouts` do spike.

```bash
# 1. Baixa os 38 CSVs de 2024 do repositório caRtola (só os que faltam) e gera o relatório só com o cache
python3 scripts/validar_pontuacao.py --baixar-cartola

# 2. Busca na API as partidas que faltam, até 20 requisições (7 s entre elas), nas rodadas 1 e 38 nessa ordem
python3 scripts/validar_pontuacao.py --rodadas 1 38 --max-requisicoes 20

# Testes (conversão igual à do backend, leitura dos pesos, dump do cache e pareamento)
python3 -m unittest discover -s scripts
```

**Fontes**

| Dado | De onde vem | Pasta (fora do git) |
|---|---|---|
| Tabela da temporada e elencos | dump da tabela `api_resposta` do backend (`cache_api_resposta.sql`) ou `fixtures_<temporada>.json` | `data/api-football/2024/` |
| Estatísticas das partidas | `fixture_<id>_players.json` / `fixture_<id>_events.json` (mesmo formato do spike), ou linhas `fixtures/players` e `fixtures/events` do dump | `data/api-football/2024/` |
| Scouts e pontos oficiais | `data/01_raw/2024/rodada-N.csv` de [caRtola](https://github.com/henriquepgomide/caRtola). Os scouts são **acumulados** na temporada; o script tira a diferença para o acumulado anterior | `data/cartola/2024/caRtola-raw/` |
| Pesos | tabela "Pontuação dos scouts" de `docs/REGRAS.md`, lida em tempo de execução | — |

**Cota.** O padrão `--max-requisicoes 0` não usa a rede nem a chave. Com orçamento, cada partida custa 1 requisição
(`fixtures/players`) e só busca `fixtures/events` quando o placar indica gol contra; uma partida só começa se couber
inteira (≥ 2 requisições restantes). Também para se a cota do dia (header da API) cair a `--reserva` (padrão 30),
porque a cota é dividida com produção. Partidas adiadas para fora da janela da rodada no Cartola (ninguém do clube
pontuou) nunca são buscadas. Nada já em cache é buscado de novo, então dá para rodar todo dia até cobrir a temporada.

**Temporada inteira.** Das 380 partidas de 2024, 28 não têm atletas pontuados no Cartola (fora da rodada) e não
entram; das 352 restantes, 30 já estão no cache (rodadas 1, 20 e 38). Faltam ~322 `fixtures/players` + os eventos das
partidas com gol contra (~10%). Dois caminhos, sem gastar a cota duas vezes:

1. Esperar o backfill de 2024 (#26) encher a tabela `api_resposta`, gerar um dump novo
   (`pg_dump --data-only -t api_resposta > data/api-football/2024/cache_api_resposta.sql`) e rodar o script sem orçamento:
   ele lê `fixtures/players` e `fixtures/events` do dump.
2. Ou rodar `--max-requisicoes N` por alguns dias, com N dentro da sobra da cota do dia.

Saídas: o trecho entre os marcadores `gerado` de `docs/VALIDACAO-PONTUACAO.md` é reescrito (a análise escrita à mão
fica) e o detalhe por atleta vai para `data/validacao-pontuacao/2024/detalhe.csv`. Use `--dados` para apontar para
outra pasta `data/` (por exemplo, a do checkout principal quando rodar de um worktree).

# Calibração da valorização (#23)

`calibrar_valorizacao.py` simula temporadas passadas do Cartola com a nossa fórmula de valorização e escolhe `k`, o
limiar e a média móvel que mais se aproximam dos preços reais. O resultado fica em
[docs/VALORIZACAO.md](../docs/VALORIZACAO.md). Só usa a biblioteca padrão (3.8+).

```bash
# Baixa os CSVs de 2023 a 2026 do repositório caRtola (só os que faltam), busca os parâmetros e gera o relatório (~5 min)
python3 scripts/calibrar_valorizacao.py --baixar

# Só simula os parâmetros propostos, sem a busca (segundos); bom para testar outros valores em ESCOLHIDOS.
# Use outro --relatorio: sem a busca, o relatório sai sem as tabelas dela
python3 scripts/calibrar_valorizacao.py --simular --relatorio /tmp/valorizacao.md

# Testes (a fórmula tem os mesmos casos de FormulaValorizacaoTests, do backend)
python3 -m unittest discover -s scripts
```

**Fontes** (fora do git):

| Dado | De onde vem | Pasta |
|---|---|---|
| Preço, variação, pontos e jogos por rodada | `data/01_raw/<temporada>/rodada-N.csv` de [caRtola](https://github.com/henriquepgomide/caRtola) | `data/cartola/<temporada>/caRtola-raw/` |
| Escalações do grupo em 2026 (opcional: patrimônio) | `arquivar_cartola.py` | `data/cartola/2026/csv/escalacoes.csv` |

Treino: 2023, 2024 e 2025; teste: 2026 (`--treino` e `--teste` mudam). Se a busca escolher valores diferentes dos
propostos (`ESCOLHIDOS`, iguais aos da migration `V13`), o script avisa. `--dados` e `--relatorio` como no script acima.

# Temporada simulada

`simular_temporada.py` gera SQL que monta, na temporada atual, rodadas simuladas com os dados do Cartola 2026
(mercado, escalação, scouts e consolidação, sem a API-Football) e o SQL que desfaz tudo. Passo a passo e travas:
[docs/SIMULACAO.md](../docs/SIMULACAO.md).
