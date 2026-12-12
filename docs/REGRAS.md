# Regras do jogo

> **Status: RASCUNHO, aguardando aprovação do grupo (#5).**
> As regras marcadas com ✅ foram extraídas dos dados reais do Cartola 2026 e reproduzem a pontuação oficial com erro zero.
> As marcadas com 🗳️ precisam de decisão do grupo; o valor proposto já está preenchido.
> Depois de aprovado, este documento vira o seed da configuração do jogo (#11). No sistema, todo valor daqui é configurável por temporada.

## 1. Time e escalação

| Regra | Valor | Status |
|---|---|---|
| Composição | 11 jogadores + 1 técnico | ✅ |
| Esquemas permitidos | 3-4-3, 3-5-2, 4-3-3, 4-4-2, 4-5-1, 5-3-2, 5-4-1 | ✅ |
| Posições | GOL, LAT, ZAG, MEI, ATA, TEC | ✅ |
| Cartoletas iniciais | C$ 100,00 | ✅ |
| Orçamento | O custo da escalação (soma dos preços do mercado da rodada) não pode passar do patrimônio | ✅ |
| Patrimônio | Começa com as cartoletas iniciais a cada temporada. Na consolidação da rodada, soma a valorização dos atletas escalados: preço na rodada seguinte − preço pago | ✅ |
| Crédito de patrimônio | O ADMIN pode dar o mesmo valor (positivo, com motivo) a **todos os times** da temporada, por exemplo um patrocínio. Vale a partir da rodada atual se o mercado estiver aberto, ou da seguinte se estiver fechado, e entra no patrimônio gravado na consolidação dessa rodada (uma única vez). Quem cria o time depois também recebe. Pode ser estornado até a rodada em que vale ser consolidada | ✅ #64 |
| Escalação não alterada | Repete a da rodada anterior (com os mesmos atletas, mesmo que agora indisponíveis ou sem clube) | ✅ |
| Escalação com atleta inválido (sem preço, fora do clube) | Atleta pontua 0; o restante vale | 🗳️ |
| Escalar atleta indisponível (contundido, suspenso, nulo) | **Permitido.** Se o atleta não jogar, pontua 0 (ou entra o reserva da posição, §1.1). O mercado mostra o status e um aviso, mas não bloqueia | ✅ decidido em 09/12/2026 |
| Suspensão | **Calculada pelo sistema na consolidação, contando os cartões** (scouts CA/CV, incluindo correções do ADMIN). Vermelho: suspenso na rodada seguinte (os amarelos do jogo da expulsão não contam). Amarelos: ao atingir `amarelos_para_suspensao` (padrão **3**, como na Série A; configurável por temporada) desde a última suspensão por amarelos, suspenso na rodada seguinte, e a contagem recomeça do zero. O atleta aparece SUSPENSO no mercado da rodada seguinte e volta a provável depois de cumpri-la. O ADMIN pode corrigir (o status manual prevalece até a próxima rodada) | ✅ decidido em 10/12/2026 |
| Status do atleta | Contundido: automático via API-Football (`/injuries`, na abertura de cada rodada). Suspenso: automático, pela contagem de cartões na consolidação. Provável/dúvida: manual (ADMIN), padrão "provável". Status manual do ADMIN prevalece sobre o automático até a abertura da próxima rodada | ✅ técnico, revisto em 10/12/2026 |

### 1.1 Reservas por posição (#55)

| Regra | Valor | Status |
|---|---|---|
| Reservas | **Opcionais**: até 1 por posição de jogador (GOL, LAT, ZAG, MEI, ATA), só de posições que o esquema tem. Técnico não tem reserva. Ligadas por temporada (`config_jogo.reservas`, padrão ligadas) | 🗳️ proposta: igual ao Cartola 2026 |
| Preço do reserva | **No máximo o preço do titular mais barato da mesma posição.** Não entra no custo da escalação nem no patrimônio (não é comprado e não valoriza) | 🗳️ proposta |
| Quando o reserva entra | O titular **não entrou em campo** (ou o clube não jogou na rodada) e o reserva **entrou em campo e fez mais pontos que o titular**. Com 0 ou menos, não entra: nos arquivos do grupo de 2026, nenhum dos 36 reservas com 0 ou menos substituiu o titular ausente | ✅ Cartola 2026 |
| Dois titulares fora na posição | O reserva entra no lugar do que fez menos pontos | 🗳️ proposta |
| Capitão substituído | O reserva **herda a braçadeira**: o bônus do capitão vale sobre os pontos dele. Nos arquivos do grupo de 2026, o `capitao_id` do time passa a ser o reserva que entrou (ex.: Christian no lugar de Arrascaeta, rodada 6) e o total oficial usa o ×1,5 sobre ele | ✅ Cartola 2026 |
| Titular que jogou | Nunca sai, mesmo com pontuação negativa (isso é a reserva de luxo, #33) | ✅ Cartola 2026 |
| Escalação repetida | A cópia automática da rodada anterior leva os reservas juntos | ✅ |

### 1.2 Reserva de luxo (#33)

Conferida contra os arquivos do grupo de 2026: das 567 escalações com reserva de luxo, a regra abaixo reproduz o
total oficial das 497 que dá para reconstruir (`ReservaLuxoCartola2026Tests`). O Cartola devolve o time já com as
trocas feitas, então o teste desfaz a troca da posição do luxo antes de aplicar a regra.

| Regra | Valor | Status |
|---|---|---|
| Reserva de luxo | **Opcional**: um dos reservas (§1.1), no máximo um por escalação. Ligada por temporada (`config_jogo.reserva_luxo`, padrão ligada; só vale com as reservas ligadas) | 🗳️ proposta: igual ao Cartola 2026 |
| Titular fora | O luxo também é o reserva da posição: se um titular não entrou em campo, vale a troca comum (§1.1), uma vez só | ✅ Cartola 2026 (41 casos) |
| Quando o luxo entra | Todos os titulares da posição jogaram e o luxo **entrou em campo e fez mais pontos que o pior deles**: entra no lugar dele, mesmo que o titular tenha jogado | ✅ Cartola 2026 (297 casos) |
| Empate | Fica o titular | ✅ Cartola 2026 (3 de 3) |
| Luxo que não entrou em campo | Não entra, nem no lugar de titular com pontuação negativa | ✅ Cartola 2026 (2 de 2) |
| Capitão | O luxo pode substituir o capitão e **herda a braçadeira**, como na troca comum | ✅ Cartola 2026 (98 casos) |
| Parciais | A troca de luxo só aparece depois que todos os titulares da posição terminaram o jogo; antes disso o titular que ainda vai jogar não tem como ser comparado | ✅ |

### Esquemas (nº de atletas por posição)

| Esquema | GOL | LAT | ZAG | MEI | ATA | TEC |
|---|---|---|---|---|---|---|
| 3-4-3 | 1 | 0 | 3 | 4 | 3 | 1 |
| 3-5-2 | 1 | 0 | 3 | 5 | 2 | 1 |
| 4-3-3 | 1 | 2 | 2 | 3 | 3 | 1 |
| 4-4-2 | 1 | 2 | 2 | 4 | 2 | 1 |
| 4-5-1 | 1 | 2 | 2 | 5 | 1 | 1 |
| 5-3-2 | 1 | 2 | 3 | 3 | 2 | 1 |
| 5-4-1 | 1 | 2 | 3 | 4 | 1 | 1 |

## 2. Capitão

| Regra | Valor | Status |
|---|---|---|
| Multiplicador do capitão | **×1,5** (igual ao Cartola 2026), parametrizável por temporada (`multiplicador_capitao`) | ✅ decidido em 09/12/2026 |
| Quem pode ser capitão | Qualquer titular, exceto o técnico | ✅ |
| Capitão obrigatório | A escalação só é salva com um capitão escolhido | ✅ |
| Capitão que não jogou | Pontua 0 e não há troca automática (comportamento do Cartola 2026) | 🗳️ |

## 3. Pontuação dos scouts ✅

| Scout | Descrição | Pontos | Posições |
|---|---|---|---|
| G | Gol | +8,0 | todas |
| A | Assistência | +5,0 | todas |
| FT | Finalização na trave | +3,0 | todas |
| FD | Finalização defendida | +1,2 | todas |
| FF | Finalização para fora | +0,8 | todas |
| FS | Falta sofrida | +0,5 | todas |
| PS | Pênalti sofrido | +1,0 | todas |
| DS | Desarme | +1,5 | todas |
| SG | Jogo sem sofrer gol | +5,0 | GOL, ZAG, LAT |
| DE | Defesa | +1,3 | GOL |
| DP | Defesa de pênalti | +7,0 | GOL |
| GS | Gol sofrido | −1,0 | GOL |
| CA | Cartão amarelo | −1,0 | todas |
| CV | Cartão vermelho | −3,0 | todas |
| GC | Gol contra | −3,0 | todas |
| PP | Pênalti perdido | −4,0 | todas |
| PC | Pênalti cometido | −1,0 | todas |
| FC | Falta cometida | −0,3 | todas |
| I | Impedimento | −0,1 | todas |

**Técnico ✅:** `pontos = (soma dos pontos de todos os jogadores do clube na partida) ÷ 11 + 1,0 se o clube venceu (scout V)`.
Entram na soma todos os jogadores do clube que pontuaram na partida, inclusive quem levou cartão sem entrar em campo; a divisão por 11 é arredondada a 2 casas. Dois técnicos no mesmo clube na rodada recebem a mesma pontuação.

| Regra | Valor | Status |
|---|---|---|
| Minutos mínimos para SG | 1 (basta entrar em campo) | 🗳️ |
| Fonte dos dados | API-Football; FT inexistente lá é contado como FD | 🗳️ |
| Correção de scouts | O admin pode corrigir até a consolidação da rodada; depois só com aviso no grupo | 🗳️ |

## 4. Mercado e rodada

| Regra | Valor | Status |
|---|---|---|
| Fechamento do mercado | **1 min antes** do 1º jogo válido da rodada (no Cartola 2026: fechou 21:29 para jogo das 21:30) | ✅ / 🗳️ |
| Partida fora da janela da rodada (adiada ou antecipada) | **Inválida**: atletas e técnicos dos dois clubes pontuam 0 naquela rodada (comportamento do Cartola 2026) | ✅ / 🗳️ |
| Atleta que não entrou em campo | Pontua 0 e nunca ganha SG. Exceção: cartão recebido no banco desconta normalmente (Cartola 2026) | ✅ |
| Reservas | Reserva por posição entra no lugar do titular que não entrou em campo (§1.1); reserva de luxo entra no lugar do pior titular da posição se pontuar mais (§1.2) | 🗳️ |

## 5. Valorização (cartoletas)

| Regra | Valor | Status |
|---|---|---|
| Fórmula | Para quem jogou: `variação = k × (pontos − referência)`, limitada a ±X, com preço mínimo. Nas 3 primeiras rodadas, `referência = limiar × preço`; depois, entra a média móvel do atleta (abaixo) | 🗳️ |
| Capitão na valorização | Não conta (só os pontos do atleta) | ✅ |
| Atleta que não jogou | Preço não muda (inclui quem só levou cartão no banco e quem teve a partida invalidada) | ✅ |
| Técnico | Valoriza como os jogadores, pela pontuação dele | 🗳️ |
| Preço inicial | Preço final de 2026 (com média e jogos) para quem continua; para os novos, a faixa da posição: GOL C$ 5,11 · LAT C$ 4,35 · ZAG C$ 4,27 · MEI C$ 3,27 · ATA C$ 3,12 · TEC C$ 8,72, com média 0. A faixa é o percentil 25 do preço final de 2026 da posição entre os atletas que jogaram; configurável por temporada | 🗳️ |

Com os preços finais de 2026, um time de atletas de preço mediano custa de C$ 57,60 a C$ 61,14 conforme o esquema (todos os atletas do arquivo), até C$ 68,00 entre os que jogaram e até C$ 80,66 entre os prováveis: sempre dentro das C$ 100,00. Um time do top 10% custa de C$ 104 a C$ 119, então não dá para escalar só os mais caros.

### Parâmetros da valorização

Proposta 🗳️, calibrada com as temporadas 2023–2026 do Cartola ([VALORIZACAO.md](VALORIZACAO.md)). Configuráveis por temporada, sem deploy.

| Parâmetro | Valor | O que faz |
|---|---|---|
| `k` | 0,22 | Cartoletas por ponto acima (ou abaixo) da referência |
| `limiar` | 0,52 | Pontos por cartoleta do preço para o preço não mudar: quem custa C$ 10,00 precisa de 5,2 pontos |
| `rodadasIniciais` | 3 | Até esta rodada (N), a referência é só `limiar × preço` |
| `janelaMedia` | 3 | Jogos da média móvel (M) |
| `pesoMedia` | 0,5 | Peso da média móvel na referência (w) |
| `variacaoMaxima` | C$ 4,50 | Limite da variação numa rodada, para cima e para baixo (X) |
| `precoMinimo` | C$ 1,00 | Piso: uma queda para nele. Quem já começa abaixo dele não sobe por causa do piso, mas também não cai mais |

**Referência (os pontos que deixam o preço parado):**

- Rodadas 1 a N: `referência = limiar × preço`.
- Depois da rodada N: `referência = w × média móvel + (1 − w) × limiar × preço`.

**Média móvel:** a média dos pontos do atleta (sem o bônus de capitão) nos últimos **M jogos** que ele fez **nesta temporada, antes da rodada** que está sendo consolidada. Só conta rodada em que ele jogou: ficar de fora não baixa nem renova a média. Pontos negativos entram como são.

- **Atleta novo ou com menos de M jogos:** cada jogo que falta entra como `limiar × preço`. Quem ainda não jogou em 2027 é avaliado só pelo preço.
- **Média do Cartola 2026:** aparece no mercado da rodada 1, mas não entra na conta: o preço inicial (o final de 2026) já a reflete.

**Exemplo** (rodada 10, preço C$ 10,00, jogos anteriores de 6, 9 e 3 pontos, 8 pontos na rodada): média móvel 6,0; referência 0,5 × 6,0 + 0,5 × 5,2 = 5,6; variação 0,22 × (8 − 5,6) = **+0,53**; preço novo C$ 10,53.

**Arredondamento:** a variação é limitada a ±X e arredondada a 2 casas (meio centavo para longe do zero); a variação mostrada é sempre preço novo − preço antigo. **Correção de scouts:** os preços da rodada seguinte são refeitos a partir da rodada corrigida.

## 6. Ligas e premiações

Proposta baseada no formato atual da liga **#Garela_afc** (campeonato + dois turnos):

| Regra | Valor | Status |
|---|---|---|
| Liga principal | Pontos corridos, soma das 38 rodadas | 🗳️ |
| Premiação do campeonato | 1º a 4º lugar | 🗳️ |
| Premiação por turno | 1º a 3º lugar no 1º turno (rodadas 1–19) e no 2º turno (20–38). O sistema mostra o ranking de cada turno (só as rodadas dele; desempate da liga dentro do turno) e o pódio dos que acabaram | 🗳️ (ranking ✅ #28) |
| Premiação mensal | Não há hoje; opcional. O ADMIN liga o ranking mensal liga a liga. A rodada entra no mês do seu **1º jogo** (horário de Brasília), mesmo que termine no mês seguinte | 🗳️ (ranking ✅ #28; regra do mês decidida em 12/12/2026) |
| Desempate | 1) maior pontuação em uma rodada; 2) maior patrimônio | 🗳️ |
| Mata-mata | Liga própria, criada pelo ADMIN com 4, 8, 16 ou 32 vagas, preenchidas por quem aceitar o convite primeiro. Chave sorteada pelo ADMIN (aleatória ou pela classificação na temporada, 1º x último) antes do fechamento da rodada inicial; depois do sorteio ninguém entra nem sai. Cada fase é uma rodada (jogo único): passa quem fizer mais pontos; quem não escalou perde para quem escalou; empate: os critérios escolhidos pelo ADMIN (pontos na temporada, maior pontuação em uma rodada, patrimônio) e, por último, o melhor cabeça de chave | ✅ #29 |
| Valores e pagamentos | Ficam **fora do sistema** (continuam no site e na planilha da liga) | 🗳️ |

## 7. Decisões pendentes (checklist para a votação)

- [x] Capitão: ×1,5, parametrizável
- [ ] Minutos mínimos para SG
- [ ] Manter a regra de partida inválida do Cartola
- [ ] Fechamento do mercado: 1 min antes ou outro intervalo
- [ ] Premiação mensal: sim ou não
- [x] Mata-mata: liga opcional, jogo único por fase e vagas pelo convite (decidido em 12/12/2026, #29)
- [ ] Critérios de desempate
- [ ] Reservas por posição (§1.1): manter ligadas no lançamento e limite de preço
- [ ] Reserva de luxo (§1.2): manter ligada no lançamento
- [ ] Valorização: fórmula e parâmetros da seção 5
- [x] Atleta indisponível: pode escalar; se não jogar, pontua 0
- [x] Suspensão: contada pelo sistema pelos cartões (vermelho ou 3 amarelos), decidido em 10/12/2026 (substitui a decisão de 09/12/2026 de usar a API-Football)
