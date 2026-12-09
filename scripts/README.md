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
