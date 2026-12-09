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
