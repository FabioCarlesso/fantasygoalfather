# Validação da pontuação: API-Football × Cartola

Issue #20. Compara, por atleta e rodada, a pontuação calculada com os dados da API-Football (conversão igual à do
backend, `ConversorScouts`) com a do Cartola na temporada **2024**, nas duas pontas com os pesos de
[REGRAS.md](REGRAS.md). Script, fontes e como estender: [scripts/README.md](../scripts/README.md#validação-da-pontuação-api-football--cartola-20).
Propostas de ajuste: [API-FOOTBALL.md](API-FOOTBALL.md#validação-contra-o-cartola-2024).

> **Tamanho da amostra:** 3 rodadas (1, 20 e 38), 30 partidas e 958 atletas × rodada, cerca de 8% da temporada.
> Os números dos scouts frequentes (DS, FS, FC, finalizações, DE) já são estáveis. Os raros (GC, PP, DP, PS, CV)
> aparecem poucas vezes ou nenhuma: não houve **nenhum gol contra** na amostra, então o caminho do GC
> (`fixtures/events`) não foi exercitado contra o Cartola. Para cobrir a temporada inteira, veja o README.

## Conclusões

1. **A pontuação bate de perto, exceto pelo desarme (DS).** Erro médio absoluto de **1,06 pt** por atleta e
   rodada, viés de **+0,13** (a API dá um pouco mais), 54% dos atletas a até ±1 pt e 95% a até ±3 pts. Trocando só o
   DS da API pelo do Cartola, o erro cai para **0,20** (94% a até ±1 pt): o DS responde por cerca de 80% do erro.
2. **DS: critério diferente, sem mapeamento melhor.** A API conta 13% mais desarmes que o Cartola (984 × 870), e
   25% mais nos laterais. A contagem só é igual em 54% dos atletas, com erro para os dois lados (de −4 a +5 por
   jogo): é ruído de critério (quem anota o lance), não um deslocamento fixo. Somar interceptações, bloqueios ou
   usar duelos ganhos piora (tabela "Mapeamentos alternativos"). O viés de +0,18 pt/atleta vem daí; LAT (+0,50) é
   a posição mais afetada.
3. **Partidas com estatísticas incompletas na API (4 de 30).** Em 3 jogos da rodada 1 e 1 da rodada 20 a API
   devolve `fixtures/players` sem cartões, com `goals.conceded` zerado nos goleiros e sem parte das assistências,
   embora o placar esteja certo. Detectável: a soma de `goals.conceded` dos goleiros ≠ placar do adversário. Explica
   todos os GS faltando (12), 24 dos 25 CA faltando, o CV de Barboza e 2 das 3 assistências faltando.
4. **Vermelho por segundo amarelo.** A API devolve `yellow=2, red=1`; o Cartola marca só **CV** (sem CA). Hoje o
   conversor dá CA 2 + CV 1 (−5 em vez de −3). 4 casos na amostra (Battaglia, Alan Ruschel, Matheus Pereira, Lyanco),
   todos fora das partidas incompletas. Com amarelo + vermelho direto (`yellow=1, red=1`, Hércules) o Cartola dá CA+CV,
   igual à API.
5. **FT (bola na trave) se perde.** O Cartola registrou 20 FT. A API não tem o campo e **não conta a trave como
   chute no gol**: G+FD do Cartola somam 255 e os chutes no gol da API, 254. A bola na trave aparece como chute
   para fora (FF, +0,8) ou nem aparece (a API tem 26 finalizações a menos no total), contra +3,0 no Cartola. A
   premissa de docs/API-FOOTBALL.md ("FT entra como FD") não se confirma. Custo médio −0,06 pt/atleta, mais nos
   atacantes (−0,10). Não há fonte para FT na API (nem em `fixtures/events`).
6. **O que já bate.** FS e FC (97% iguais), I e PS (100%), G (100%), finalizações no gol (98%), DE sem viés (179 ×
   180, ±1 por jogo em 24% dos goleiros) e **SG 100% igual** com 1 minuto mínimo: é o critério do Cartola (bom
   argumento para a decisão pendente "Minutos mínimos para SG" em REGRAS.md).
7. **Atribuição pontual.** Renato Kayzer (Fortaleza) aparece na API dentro de `Criciuma 1x1 Juventude`, como
   jogador do Criciuma, com as estatísticas idênticas às do Cartola no jogo do Fortaleza; e um amarelo do Palmeiras
   na rodada 38 foi para Marcos Rocha na API e para Richard Ríos no Cartola. Casos isolados, para o ADMIN corrigir
   (REGRAS.md: "Correção de scouts").
8. **Conferência do lado do Cartola.** Os CSVs do caRtola trazem os scouts **acumulados**; a diferença para a
   rodada anterior × pesos do Cartola 2024 reproduz `pontos_num` em 100% das 11.168 linhas. Os pesos de 2024 só
   diferem dos de 2026 em DS (1,2 × 1,5) e DE (1,0 × 1,3).

<!-- inicio:gerado por scripts/validar_pontuacao.py -->

_Gerado por `python3 scripts/validar_pontuacao.py --rodadas 1 38 20`._

## Amostra

- Temporada **2024**, rodadas pedidas: 1, 38, 20.
- Partidas comparadas: **30** (rodadas 1, 20, 38).
- Atleta × rodada pareados: **958**. Sem par: 1 da API e 2 do Cartola (lista no fim).
- Requisições reais à API nesta execução: 0.
- Conferência do lado do Cartola: os scouts por rodada (diferença dos acumulados) × pesos do Cartola 2024 reproduzem `pontos_num` em **11168 de 11168** linhas das rodadas 1–38.

## Erro geral

Os dois lados usam os **pesos de docs/REGRAS.md** (2026): a diferença medida é só a da fonte de dados (API-Football × scouts oficiais do Cartola). Diferença = API − Cartola.

| Recorte | Atletas | Erro médio absoluto | Viés médio | RMSE | Iguais | Até ±1 pt | Até ±3 pts | Média Cartola | Média API |
|---|---|---|---|---|---|---|---|---|---|
| Todas as partidas | 958 | 1,06 | +0,13 | 1,65 | 42% | 54% | 95% | 3,41 | 3,54 |
| Sem partidas incompletas | 828 | 1,05 | +0,09 | 1,65 | 44% | 54% | 94% | 3,46 | 3,55 |
| Sem incompletas e com o DS do Cartola (só para medir o peso do DS) | 828 | 0,20 | -0,08 | 0,54 | 80% | 94% | 100% | 3,46 | 3,38 |

**Partidas incompletas** (gols sofridos pelo goleiro na API ≠ placar do adversário): 4 de 30. r1 Cruzeiro 3x2 Botafogo (Cruzeiro, Botafogo); r1 Vasco DA Gama 2x1 Gremio (Vasco DA Gama, Gremio); r1 Sao Paulo 1x2 Fortaleza EC (Sao Paulo, Fortaleza EC); r20 Gremio 1x0 Vasco DA Gama (Vasco DA Gama).

## Erro por posição

| Posição | Atletas | Erro médio abs. | Viés | Média Cartola | Média API | Maior desvio |
|---|---|---|---|---|---|---|
| GOL | 63 | 0,50 | +0,20 | 3,82 | 4,02 | +2,60 (Lucão, r1) |
| LAT | 150 | 1,35 | +0,35 | 4,21 | 4,56 | +6,80 (Juninho Capixaba, r38) |
| ZAG | 149 | 1,09 | +0,24 | 3,04 | 3,28 | +7,00 (Brítez, r1) |
| MEI | 329 | 1,26 | +0,10 | 2,93 | 3,03 | +6,00 (Bruno Gomes, r1) |
| ATA | 267 | 0,77 | -0,04 | 3,68 | 3,64 | -5,30 (Marinho, r20) |

## Erro por scout

Contagem somada na amostra, diferença média por atleta (API − Cartola), % de atletas com a contagem igual e quanto o scout contribui para o viés de pontos (peso × diferença média). A soma da coluna "Viés em pts" é o viés médio geral.

| Scout | API | Cartola | Dif. média | Dif. abs. média | Contagem igual | Viés em pts | Erro abs. em pts |
|---|---|---|---|---|---|---|---|
| DS | 984 | 870 | +0,12 | 0,62 | 54% | +0,18 | 0,93 |
| FF | 314 | 319 | -0,01 | 0,11 | 89% | -0,00 | 0,09 |
| FT | 0 | 20 | -0,02 | 0,02 | 98% | -0,06 | 0,06 |
| CA | 141 | 157 | -0,02 | 0,04 | 97% | +0,02 | 0,04 |
| FD | 179 | 180 | -0,00 | 0,02 | 98% | -0,00 | 0,03 |
| A | 52 | 55 | -0,00 | 0,00 | 100% | -0,02 | 0,02 |
| FS | 723 | 712 | +0,01 | 0,03 | 97% | +0,01 | 0,02 |
| DE | 179 | 180 | -0,00 | 0,02 | 98% | -0,00 | 0,02 |
| GS | 64 | 76 | -0,01 | 0,01 | 99% | +0,01 | 0,01 |
| FC | 760 | 753 | +0,01 | 0,03 | 97% | -0,00 | 0,01 |
| G | 75 | 75 | +0,00 | 0,00 | 100% | +0,00 | 0,00 |
| PS | 7 | 7 | +0,00 | 0,00 | 100% | +0,00 | 0,00 |
| SG | 95 | 95 | +0,00 | 0,00 | 100% | +0,00 | 0,00 |
| DP | 1 | 1 | +0,00 | 0,00 | 100% | +0,00 | 0,00 |
| CV | 11 | 12 | -0,00 | 0,00 | 100% | +0,00 | 0,00 |
| PP | 2 | 2 | +0,00 | 0,00 | 100% | -0,00 | 0,00 |
| PC | 8 | 8 | +0,00 | 0,00 | 100% | -0,00 | 0,00 |
| I | 87 | 87 | +0,00 | 0,00 | 100% | -0,00 | 0,00 |

### Erro por scout e posição (viés em pts por atleta)

| Posição | DS | FS | FC | FD | FF | FT | SG | DE | GS | CA | A | G |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| GOL | +0,02 | +0,01 | -0,00 | +0,00 | +0,00 | +0,00 | +0,00 | -0,02 | +0,19 | -0,00 | +0,00 | +0,00 |
| LAT | +0,50 | +0,00 | -0,00 | -0,01 | -0,04 | -0,04 | +0,00 | +0,00 | -0,00 | -0,00 | -0,07 | +0,00 |
| ZAG | +0,20 | +0,01 | -0,00 | -0,01 | +0,04 | -0,04 | +0,00 | +0,00 | -0,00 | +0,01 | +0,00 | +0,00 |
| MEI | +0,16 | -0,01 | -0,00 | +0,00 | -0,00 | -0,06 | +0,00 | +0,00 | -0,00 | +0,01 | +0,00 | +0,00 |
| ATA | +0,04 | +0,02 | -0,00 | +0,00 | -0,01 | -0,10 | +0,00 | +0,00 | -0,00 | +0,04 | -0,02 | +0,00 |

## Mapeamentos alternativos

Cada linha compara uma expressão das estatísticas da API com a soma dos scouts do Cartola indicada. ✓ = mapeamento atual (docs/API-FOOTBALL.md).

| Scout | Expressão na API | Cartola | Posições | Total API | Total Cartola | Dif. média | Dif. abs. média | Igual |
|---|---|---|---|---|---|---|---|---|
| DS | DS ✓ | DS | todas | 984 | 870 | +0,12 | 0,62 | 54% |
| DS | desarmes + interceptações | DS | todas | 1499 | 870 | +0,66 | 0,85 | 47% |
| DS | desarmes + bloqueios | DS | todas | 1186 | 870 | +0,33 | 0,75 | 50% |
| DS | desarmes + interceptações + bloqueios | DS | todas | 1701 | 870 | +0,87 | 1,04 | 42% |
| DS | duelos ganhos | DS | todas | 3090 | 870 | +2,32 | 2,40 | 21% |
| FS | FS ✓ | FS | todas | 723 | 712 | +0,01 | 0,03 | 97% |
| FC | FC ✓ | FC | todas | 760 | 753 | +0,01 | 0,03 | 97% |
| Final. | chutes no gol (G+FD+FT) ✓ | G+FD+FT | todas | 254 | 275 | -0,02 | 0,03 | 97% |
| Final. | chutes no gol (G+FD) | G+FD | todas | 254 | 255 | -0,00 | 0,02 | 98% |
| Final. | chutes totais (G+FD+FT+FF) ✓ | G+FD+FT+FF | todas | 568 | 594 | -0,03 | 0,11 | 90% |
| FD | FD + FT = chutes no gol − gols ✓ | FD+FT | todas | 179 | 200 | -0,02 | 0,03 | 97% |
| FF | FF = chutes − chutes no gol ✓ | FF | todas | 314 | 319 | -0,01 | 0,11 | 89% |
| DE | DE = defesas ✓ | DE | GOL | 179 | 180 | -0,02 | 0,27 | 76% |
| GS | GS = gols sofridos ✓ | GS | GOL | 64 | 76 | -0,19 | 0,19 | 89% |
| A | A ✓ | A | todas | 52 | 55 | -0,00 | 0,00 | 100% |
| I | I ✓ | I | todas | 87 | 87 | +0,00 | 0,00 | 100% |
| CA | CA ✓ | CA | todas | 141 | 157 | -0,02 | 0,04 | 97% |
| CA | CA sem os 2 amarelos do vermelho por 2º amarelo | CA | todas | 133 | 157 | -0,03 | 0,03 | 97% |
| CV | CV ✓ | CV | todas | 11 | 12 | -0,00 | 0,00 | 100% |

## Scouts objetivos divergentes

Atletas com diferença em G, A, CA, CV, GS, GC, PP, PS, PC, DP (scouts que não dependem de interpretação).

| Rodada | Partida | Atleta | Posição | Minutos (API) | Incompleta | API | Cartola |
|---|---|---|---|---|---|---|---|
| 1 | Internacional 2x1 Bahia | Renê | LAT | 90 |  | — | A1 |
| 1 | Cruzeiro 3x2 Botafogo | Rafael Elias | ATA | 22 | sim | G1 | G1 CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Arthur Gomes | ATA | 68 | sim | A1 | A1 CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Zé Ivaldo | ZAG | 90 | sim | — | CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Anderson | GOL | 90 | sim | — | GS2 |
| 1 | Cruzeiro 3x2 Botafogo | Rafa Silva | ATA | 68 | sim | G1 | G1 CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Danilo Barbosa | MEI | 16 | sim | G1 | G1 CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Alexander Barboza | ZAG | 6 | sim | — | CV1 |
| 1 | Cruzeiro 3x2 Botafogo | Júnior Santos | ATA | 90 | sim | — | A1 CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Gregore | MEI | 74 | sim | — | CA1 |
| 1 | Cruzeiro 3x2 Botafogo | Gatito Fernández | GOL | 90 | sim | — | GS3 |
| 1 | Vasco DA Gama 2x1 Gremio | João Victor | ZAG | 26 | sim | — | CA1 |
| 1 | Vasco DA Gama 2x1 Gremio | Rossi | ATA | 64 | sim | A1 | A1 CA1 |
| 1 | Vasco DA Gama 2x1 Gremio | Lucas Piton | LAT | 90 | sim | — | CA1 |
| 1 | Vasco DA Gama 2x1 Gremio | Léo Jardim | GOL | 90 | sim | — | GS1 |
| 1 | Vasco DA Gama 2x1 Gremio | Sforza | MEI | 90 | sim | — | CA1 |
| 1 | Vasco DA Gama 2x1 Gremio | João Pedro Galvão | ATA | 45 | sim | — | CA1 |
| 1 | Vasco DA Gama 2x1 Gremio | Cuiabano | LAT | 74 | sim | — | A1 |
| 1 | Vasco DA Gama 2x1 Gremio | Marchesín | GOL | 90 | sim | — | GS2 |
| 1 | Corinthians 0x0 Atletico-MG | Battaglia | MEI | 49 |  | CA2 CV1 | CV1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Rodrigo Nestor | MEI | 14 | sim | — | CA1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Luciano | ATA | 76 | sim | — | CA1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Rafael | GOL | 90 | sim | — | GS2 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Lucero | ATA | 83 | sim | G1 | G1 CA1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Pochettino | MEI | 90 | sim | A1 | A1 CA1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | João Ricardo | GOL | 90 | sim | — | GS1 |
| 1 | Sao Paulo 1x2 Fortaleza EC | Brítez | ZAG | 90 | sim | — | CA1 |
| 38 | Palmeiras 0x1 Fluminense | Marcos Rocha | LAT | 30 |  | CA1 | — |
| 38 | Palmeiras 0x1 Fluminense | Richard Ríos | MEI | 97 |  | — | CA1 |
| 38 | Juventude 0x1 Cruzeiro | Alan Ruschel | LAT | 34 |  | CA2 CV1 | CV1 |
| 38 | Juventude 0x1 Cruzeiro | Matheus Pereira | MEI | 90 |  | CA2 CV1 | CV1 |
| 20 | Gremio 1x0 Vasco DA Gama | Dodi | MEI | 89 | sim | — | CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Kannemann | ZAG | 90 | sim | — | CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Pavón | ATA | 72 | sim | A1 | A1 CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Mateus Carvalho | MEI | 90 | sim | — | CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Lucas Piton | LAT | 70 | sim | — | CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Paulo Henrique | LAT | 88 | sim | — | CA1 |
| 20 | Gremio 1x0 Vasco DA Gama | Léo Jardim | GOL | 90 | sim | — | GS1 |
| 20 | Gremio 1x0 Vasco DA Gama | David | ATA | 90 | sim | — | CA1 |
| 20 | Atletico-MG 2x1 Corinthians | Lyanco | ZAG | 52 |  | CA2 CV1 | CV1 |

## SG divergente

SG na API é calculado pelo placar, posição do Cartola (GOL/LAT/ZAG) e minutos ≥ 1.

Nenhuma.

## Maiores desvios

| Rodada | Atleta | Posição | Partida | Cartola | API | Dif. | Scouts (API − Cartola) |
|---|---|---|---|---|---|---|---|
| 1 | Brítez | ZAG | Sao Paulo 1x2 Fortaleza EC | 1,40 | 8,40 | +7,00 | DS+4 CA-1 |
| 38 | Juninho Capixaba | LAT | RB Bragantino 5x1 Criciuma | 7,60 | 14,40 | +6,80 | FF+1 DS+4 |
| 1 | Renê | LAT | Internacional 2x1 Bahia | 11,70 | 5,20 | -6,50 | A-1 DS-1 |
| 1 | Bruno Gomes | MEI | Internacional 2x1 Bahia | 0,10 | 6,10 | +6,00 | DS+4 |
| 1 | Richard Ríos | MEI | Vitoria 0x1 Palmeiras | 10,20 | 16,20 | +6,00 | DS+4 |
| 38 | Gregore | MEI | Botafogo 2x1 Sao Paulo | 18,70 | 12,70 | -6,00 | DS-4 |
| 20 | Roni | MEI | Flamengo 2x0 Atletico Goianiense | 1,70 | 7,70 | +6,00 | DS+4 |
| 20 | Ricardo Ryller | MEI | Palmeiras 0x2 Vitoria | 0,70 | 6,70 | +6,00 | DS+4 |
| 20 | Samuel Xavier | LAT | RB Bragantino 0x1 Fluminense | 6,90 | 12,90 | +6,00 | DS+4 |
| 20 | Denilson | MEI | Cuiaba 1x2 Atletico Paranaense | 5,80 | 11,70 | +5,90 | FF-2 DS+5 |
| 20 | Marinho | ATA | Fortaleza EC 1x0 Sao Paulo | 8,20 | 2,90 | -5,30 | FF-1 DS-3 |
| 20 | Lyanco | ZAG | Atletico-MG 2x1 Corinthians | -0,30 | -5,30 | -5,00 | DS-2 CA+2 |
| 20 | Allan | MEI | Botafogo 0x3 Cruzeiro | 5,40 | 0,40 | -5,00 | FS-1 DS-3 |
| 20 | Mateus Carvalho | MEI | Gremio 1x0 Vasco DA Gama | 1,90 | 6,70 | +4,80 | FF+1 DS+2 CA-1 |
| 1 | Everton Ribeiro | MEI | Internacional 2x1 Bahia | 6,00 | 1,50 | -4,50 | DS-3 |

## Sem par

Jogadores que entraram em campo (ou levaram cartão no banco) numa partida comparada e não foram pareados pelo nome + clube + posição.

| Fonte | Rodada | Partida | Nome | Posição | Minutos | Pontos |
|---|---|---|---|---|---|---|
| API | 1 | Criciuma 1x1 Juventude | Renato Kayzer | F | 86 | 9,60 |
| Cartola | 1 | Sao Paulo 1x2 Fortaleza EC | Renato Kayzer (Renato Kayzer de Souza) | ATA | entrou | 9,60 |
| Cartola | 38 | Bahia 2x0 Atletico Goianiense | Adriel (Adriel Vasconcelos Ramos) | GOL | banco | -1,00 |

<!-- fim:gerado -->
