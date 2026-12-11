# Valorização de preços: calibração

Issue #23. Como foram escolhidos os parâmetros da valorização propostos em [REGRAS.md §5](REGRAS.md#5-valorização-cartoletas).
Script, fontes e como rodar de novo: [scripts/README.md](../scripts/README.md#calibração-da-valorização-23).

> **Status: proposta 🗳️.** O grupo ainda precisa aprovar. Todos os valores mudam pela API ADMIN, sem deploy.

## Proposta

| `k` | `limiar` | Rodadas iniciais (N) | Média móvel (M jogos) | Peso da média (w) | Variação máxima (X) | Preço mínimo |
|---|---|---|---|---|---|---|
| 0,22 | 0,52 | 3 | 3 | 0,5 | C$ 4,50 | C$ 1,00 |

```
variação   = k × (pontos − referência), limitada a ±X e arredondada a 2 casas
referência = limiar × preço                                     rodadas 1 a N
           = w × média móvel + (1 − w) × limiar × preço         depois
```

A média móvel é a dos pontos do atleta nos últimos M jogos da temporada antes da rodada; os jogos que faltam entram
como `limiar × preço`. Definição completa e casos especiais em REGRAS.md §5.

## Método

1. **Dados:** preço, variação, pontos e jogos de cada atleta depois de cada rodada, de 2023 a 2026, do repositório
   público [caRtola](https://github.com/henriquepgomide/caRtola) (o arquivo do Cartola deste projeto só tem o preço
   do fim de 2026). Só entram na distribuição as rodadas em que o atleta jogou (os jogos acumulados subiram 1).
2. **Simulação:** cada temporada é refeita do começo ao fim. O atleta parte do preço real de estreia e, daí em diante,
   o preço é só o nosso: os erros se acumulam, como aconteceria no jogo.
3. **Erro** (em C$, soma de três partes): *distribuição*, a distância entre as variações simuladas e as oficiais
   (Wasserstein: diferença média entre os valores ordenados), média das quatro fases da temporada; *inflação*, a
   diferença do preço médio do mercado a cada rodada; *preço*, a diferença por atleta.
4. **Escolha:** busca em grade de `k`, `limiar` e da referência nas temporadas 2023, 2024 e 2025. **2026 ficou de fora**
   e só serviu para conferir: é a temporada com os mesmos pesos de scout do nosso jogo.
5. **Sem busca:** N = 3 vem da issue; X é o percentil 99,9 de |variação oficial| do treino, arredondado a 0,50; o preço
   mínimo é uma escolha (o menor preço oficial nessas temporadas foi C$ 0,63).

## Conclusões

1. **A distribuição de variações fica parecida com a do Cartola.** Em 2026, fora da amostra: desvio de C$ 0,86 contra
   C$ 0,87, 90% central de −1,14 a +1,65 contra −1,25 a +1,61, e 41,3% de altas contra 43,2%.
2. **Sem inflação relevante.** O preço médio do mercado em 2026 termina em C$ 5,19 contra C$ 4,99 no Cartola; a
   diferença não passa de C$ 0,20 nas rodadas da tabela. É o que o limiar controla: baixo demais, tudo sobe.
3. **A média móvel sozinha não serve.** Com peso 1 (depois da rodada 3, comparar só com a própria média) a
   distribuição também bate, mas o preço deixa de ter âncora: quem rende 8 pontos todo jogo a C$ 3 nunca mais sobe. O
   erro por atleta sobe de C$ 0,49 para C$ 0,79 em 2026. Por isso o peso é 0,5: metade é a média móvel, metade o preço.
4. **As escolhas são estáveis.** Deixando de fora uma temporada por vez, a busca escolhe sempre a mesma referência,
   com o mesmo `k` e o limiar entre 0,52 e 0,54.

## Limites

- **O Cartola não publica a fórmula**, e a dele é diferente. Na rodada 1 ela é linear em pontos e preço (R² acima de
  0,999 em 2024 e 2026); depois, parece descontar quase todo o ganho do jogo anterior, e a sensibilidade cai ao longo
  da temporada (tabela "Como a variação oficial se comporta"). A nossa usa um `k` só.
- **Início mais calmo que o do Cartola.** Por causa do `k` único, nas rodadas 1 a 3 as nossas variações têm de
  57% a 78% do desvio das oficiais, conforme o ano, e da 20 em diante são de 4% a 12% maiores. Quem quiser um começo mais agitado pode subir o
  `k` antes da rodada 1 e baixar depois, pela API.
- **Quedas fortes são mais raras** que no Cartola: em 2026, o percentil 1 é −1,64 contra −1,90.
- **2023 ajusta pior** que as outras: as variações oficiais das primeiras rodadas foram muito maiores que as dos outros
  anos.
- **Dados:** a simulação de 2023 e a de 2025 começam na rodada 2, porque o primeiro arquivo não traz os pontos (2023)
  ou é de antes da estreia (2025). 2022 ficou de fora: não informa quem entrou em campo na rodada 2, e a pontuação é
  mais antiga.
- **Pontos de outra fonte.** A calibração usa os pontos do Cartola; os nossos vêm da API-Football, com erro médio de 1
  ponto por atleta ([VALIDACAO-PONTUACAO.md](VALIDACAO-PONTUACAO.md)). O efeito nos preços não foi medido.
- **Preços iniciais de 2027.** Os atletas novos entram baratos (percentil 25 da posição), e os que continuam, com o
  preço do *fim* de 2026. O Cartola refaz os preços na virada do ano (de 505 atletas no fim de 2025 e na rodada 1 de
  2026, só 25 mantiveram o preço); a simulação parte dos preços de estreia dele, então este efeito não foi medido.
- **Patrimônio do grupo:** a simulação repete as escalações de 2026, escolhidas olhando os preços do Cartola.

- **A conferência em 2026 não é totalmente cega.** Os números vieram só de 2023 a 2025, mas a ideia de misturar a média
  com o preço veio de uma exploração que olhou todas as temporadas.
- **Só o jogo anterior (M = 1) erraria menos** (última linha da busca). Ficou fora porque não é uma média móvel, como
  pede a issue, e faria o preço subir e descer a cada rodada, como no Cartola. Dá para adotar com `janelaMedia = 1`.

## Resultados

<!-- inicio:gerado por scripts/calibrar_valorizacao.py -->

_Gerado por `python3 scripts/calibrar_valorizacao.py`._

### Dados

| Temporada | Rodadas | Atleta × rodada (jogou) | Pontos por jogo | Preço médio (jogou) | Pontos ÷ preço | Uso |
|---|---|---|---|---|---|---|
| 2023 | 2–38 | 11808 | 3,35 | 6,75 | 0,497 | treino |
| 2024 | 1–38 | 11794 | 3,26 | 5,90 | 0,552 | treino |
| 2025 | 2–38 | 11492 | 3,63 | 6,92 | 0,525 | treino |
| 2026 | 1–38 | 11914 | 3,68 | 6,79 | 0,542 | teste |

### Como a variação oficial se comporta

Ajuste por mínimos quadrados da variação oficial, todas as temporadas: `variação = k × (pontos − limiar × preço)` e, na segunda parte, com os pontos do jogo anterior do atleta.

| Rodadas | n | k | limiar | R² | k (com o jogo anterior) | peso do jogo anterior | R² |
|---|---|---|---|---|---|---|---|
| 1 | 673 | 0,351 | 0,51 | 1,000 | — | — | — |
| 2–3 | 2518 | 0,291 | 0,51 | 0,879 | 0,268 | 0,000 | 0,934 |
| 4–10 | 8899 | 0,230 | 0,52 | 0,827 | 0,225 | −0,087 | 0,947 |
| 11–19 | 10998 | 0,188 | 0,53 | 0,720 | 0,188 | −0,114 | 0,960 |
| 20–38 | 23920 | 0,165 | 0,54 | 0,655 | 0,167 | −0,121 | 0,964 |

### Busca

245 combinações: k de 0,16 a 0,28, limiar de 0,46 a 0,58 e 5 referências, com N = 3, X = 4,50 e preço mínimo 1,00. Melhor de cada referência no treino (2023, 2024, 2025) e o erro dela no teste (2026), em C$:

| Referência depois da rodada 3 | k | limiar | Erro no treino | Teste: distribuição | inflação | preço | total |
|---|---|---|---|---|---|---|---|
| só limiar × preço | 0,20 | 0,52 | 0,85 | 0,15 | 0,11 | 0,54 | 0,81 |
| **50% da média de 3 jogos + 50% do limiar × preço** | 0,22 | 0,52 | 0,74 | 0,12 | 0,09 | 0,49 | 0,70 |
| 50% da média de 5 jogos + 50% do limiar × preço | 0,22 | 0,52 | 0,79 | 0,12 | 0,10 | 0,53 | 0,75 |
| 100% da média de 3 jogos | 0,22 | 0,52 | 0,96 | 0,12 | 0,05 | 0,79 | 0,96 |
| 100% da média de 5 jogos | 0,22 | 0,52 | 0,94 | 0,12 | 0,07 | 0,75 | 0,94 |
| 50% do jogo anterior + 50% do limiar × preço (fora da escolha) | 0,22 | 0,52 | 0,68 | 0,12 | 0,08 | 0,44 | 0,64 |

Validação cruzada: escolhendo com três temporadas e medindo na que ficou de fora.

| Fora | Referência escolhida | k | limiar | distribuição | inflação | preço | total | total com os propostos | melhor possível na própria temporada |
|---|---|---|---|---|---|---|---|---|---|
| 2023 | 50% da média de 3 jogos + 50% do limiar × preço | 0,22 | 0,54 | 0,19 | 0,11 | 0,72 | 1,02 | 0,95 | 0,94 |
| 2024 | 50% da média de 3 jogos + 50% do limiar × preço | 0,22 | 0,52 | 0,11 | 0,10 | 0,49 | 0,70 | 0,70 | 0,63 |
| 2025 | 50% da média de 3 jogos + 50% do limiar × preço | 0,22 | 0,54 | 0,10 | 0,10 | 0,46 | 0,66 | 0,59 | 0,59 |
| 2026 | 50% da média de 3 jogos + 50% do limiar × preço | 0,22 | 0,52 | 0,12 | 0,09 | 0,49 | 0,70 | 0,70 | 0,70 |

### Parâmetros propostos

| k | Limiar | Rodadas iniciais | Janela (jogos) | Peso da média | Variação máxima | Preço mínimo |
|---|---|---|---|---|---|---|
| 0,22 | 0,52 | 3 | 3 | 0,50 | C$ 4,50 | C$ 1,00 |

### Variações simuladas × oficiais

Só de quem jogou, em C$. **2026** não participou da escolha.

| Temporada | Variação | Média | Desvio | Mín. | P1 | P5 | P25 | P50 | P75 | P95 | P99 | Máx. | Altas | Quedas |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 2023 | oficial | 0,003 | 0,87 | −5,51 | −2,04 | −1,32 | −0,47 | −0,05 | 0,42 | 1,49 | 2,56 | 6,04 | 46,0% | 53,3% |
| 2023 | simulada | −0,010 | 0,81 | −2,93 | −1,53 | −1,10 | −0,53 | −0,15 | 0,39 | 1,53 | 2,50 | 4,50 | 40,4% | 58,7% |
| 2024 | oficial | 0,001 | 0,81 | −3,98 | −1,74 | −1,17 | −0,46 | −0,09 | 0,35 | 1,46 | 2,57 | 6,09 | 43,4% | 56,0% |
| 2024 | simulada | 0,011 | 0,80 | −2,69 | −1,50 | −1,06 | −0,50 | −0,13 | 0,38 | 1,54 | 2,54 | 4,50 | 41,0% | 58,1% |
| 2025 | oficial | 0,001 | 0,86 | −3,99 | −1,87 | −1,25 | −0,50 | −0,09 | 0,42 | 1,51 | 2,58 | 7,28 | 43,9% | 55,6% |
| 2025 | simulada | 0,001 | 0,86 | −3,03 | −1,63 | −1,13 | −0,55 | −0,15 | 0,43 | 1,61 | 2,70 | 4,50 | 41,0% | 58,2% |
| 2026 | oficial | 0,001 | 0,87 | −3,92 | −1,90 | −1,25 | −0,52 | −0,10 | 0,41 | 1,61 | 2,70 | 5,67 | 43,2% | 56,2% |
| 2026 | simulada | 0,012 | 0,86 | −2,47 | −1,64 | −1,14 | −0,53 | −0,15 | 0,42 | 1,65 | 2,74 | 4,50 | 41,3% | 57,8% |

Desvio das variações por fase da temporada (simulado / oficial):

| Temporada | Rodadas 1–3 | Rodadas 4–10 | Rodadas 11–19 | Rodadas 20–38 |
|---|---|---|---|---|
| 2023 | 0,85 / 1,48 | 0,81 / 0,94 | 0,80 / 0,82 | 0,80 / 0,77 |
| 2024 | 0,79 / 1,11 | 0,83 / 0,92 | 0,79 / 0,76 | 0,80 / 0,73 |
| 2025 | 0,82 / 1,05 | 0,86 / 0,99 | 0,85 / 0,84 | 0,87 / 0,79 |
| 2026 | 0,87 / 1,20 | 0,83 / 0,96 | 0,86 / 0,85 | 0,87 / 0,78 |

Concordância por atleta: correlação das variações, correlação e erro médio dos preços no fim da temporada, e quantas variações bateram no limite X.

| Temporada | Correlação das variações | Correlação dos preços finais | Erro do preço final | No limite |
|---|---|---|---|---|
| 2023 | 0,86 | 0,92 | 0,86 | 5 de 11808 |
| 2024 | 0,89 | 0,95 | 0,62 | 3 de 11794 |
| 2025 | 0,89 | 0,95 | 0,62 | 5 de 11492 |
| 2026 | 0,88 | 0,95 | 0,68 | 8 de 11914 |

### Inflação

Preço médio de todos os atletas do mercado depois da rodada (simulado / oficial):

| Temporada | R2 | R5 | R10 | R15 | R20 | R25 | R30 | R38 |
|---|---|---|---|---|---|---|---|---|
| 2023 | 5,30 / 5,29 | 5,21 / 5,20 | 5,04 / 5,02 | 5,04 / 5,00 | 5,01 / 5,01 | 4,87 / 4,93 | 4,76 / 4,87 | 4,63 / 4,78 |
| 2024 | 4,76 / 4,78 | 4,75 / 4,74 | 4,69 / 4,66 | 4,66 / 4,56 | 4,64 / 4,57 | 4,68 / 4,54 | 4,68 / 4,51 | 4,59 / 4,44 |
| 2025 | 5,82 / 5,81 | 5,62 / 5,62 | 5,48 / 5,49 | 5,39 / 5,42 | 5,26 / 5,30 | 5,21 / 5,25 | 5,15 / 5,17 | 5,09 / 5,07 |
| 2026 | 5,45 / 5,47 | 5,37 / 5,41 | 5,23 / 5,31 | 5,13 / 5,23 | 5,00 / 5,05 | 5,16 / 5,06 | 5,15 / 5,02 | 5,19 / 4,99 |

### Patrimônio dos times do grupo em 2026

Com as escalações reais dos 15 times arquivados e C$ 100 no começo, somando as variações dos escalados nas 38 rodadas (sem conferir se o time caberia no patrimônio a cada rodada):

| Variações | Menor | Mediana | Média | Maior |
|---|---|---|---|---|
| oficiais | 117,75 | 147,10 | 150,33 | 190,43 |
| simuladas | 120,10 | 160,26 | 156,83 | 181,89 |

Correlação entre os dois patrimônios finais: 0,61.

<!-- fim:gerado -->
