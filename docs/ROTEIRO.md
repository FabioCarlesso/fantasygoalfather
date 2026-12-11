# Roteiro de execução em ondas

Roteiro do [plano](PLANO.md) quebrado em **40 issues**, agrupadas em **ondas** pelas dependências entre elas. Revisado em
11/12/2026 (#57): veja [Situação](#situação-em-11122026).

## Como funciona o modelo de ondas

- **Onda = camada de dependência.** Uma issue fica na onda *n* quando sua dependência mais tardia está na onda *n − 1*. Tudo dentro da mesma onda é **independente e pode ser feito em paralelo**.
- **Ondas não são barreiras.** Uma issue pode começar assim que **as suas** dependências estiverem fechadas, mesmo que a onda anterior ainda tenha itens abertos. A milestone de cada onda marca a data-alvo, não a data de início.
- **Prioridade dentro da onda:** 🔴 caminho crítico (folga zero) → 🟠 necessária para o lançamento → ⚪ demais.
- **Folga** = quantas ondas a issue pode atrasar sem atrasar o lançamento de **27/01/2027** (1ª rodada do Brasileirão 2027).
- **Ondas 8 e 9** vêm depois do lançamento por prioridade, não por dependência.
- **Rastreamento:** cada issue tem a label `onda-N` e a milestone da onda. As labels `lancamento` e `caminho-critico` marcam a prioridade. O corpo de cada issue lista *Depende de*, *Desbloqueia* e *Pode rodar em paralelo com*.

## Visão geral

| Onda | Data-alvo | Foco | Issues | Situação |
|---|---|---|---|---|
| **Onda 0 – Fundação** | 13/12/2026 | Bases independentes: esqueletos, design, backup urgente, spike de dados e regras do grupo | #1 #2 #3 #4 #5 #6 #35 | ✅ código em 09/12 (PR #36); abertas: #5 votação, #6 plano pago, #35 teste com o grupo |
| **Onda 1 – Plataforma** | 19/12/2026 | CI, deploy, login, catálogo, regras configuráveis, layout responsivo e gestão de usuários | #7 #8 #9 #10 #11 #37 #42 | ✅ 09–10/12 (PRs #40, #44) |
| **Onda 2 – Integrações e motor** | 27/12/2026 | Sincronização com a API-Football, motor de pontuação, importação do Cartola e observabilidade | #12 #13 #14 #15 | ✅ código em 10/12 (PR #45); aberta: #12 configuração em produção |
| **Onda 3 – Scouts e mercado** | 03/01/2027 | Ingestão de scouts e API de mercado | #16 #17 | ✅ 10/12 (PR #46) |
| **Onda 4 – Ciclo da rodada e escalação** | 10/01/2027 | Automação da rodada, escalação e validação da pontuação | #18 #19 #20 | ✅ 10/12 (PR #51) |
| **Onda 5 – Experiência do jogo** | 18/01/2027 | Telas de mercado e escalação, admin, valorização, liga e parciais | #21 #22 #23 #24 #25 | ✅ 11/12 (PR #52) |
| **Onda 6 – Ensaio geral** | 23/01/2027 | Temporada simulada com o Cartola 2026 e beta com o grupo | #26 | 🟡 simulação em produção desde 11/12 (PR #54) |
| **Onda 7 – Lançamento** | 26/01/2027 | Landing page, reservas por posição, operação (backup e alertas) e checklist da rodada 1 (estreia 27/01/2027) | #12 #27 #55 #56 | ⏳ |
| **Onda 8 – Pós-lançamento** | 28/02/2027 | Rankings por mês e turno, mata-mata e reserva de luxo | #28 #29 #33 | ⏳ |
| **Onda 9 – Extras** | 31/03/2027 | Notificações, estatísticas e Hall da fama | #30 #31 #32 | ⏳ |

## Situação em 11/12/2026

As ondas 0 a 5 foram entregues em três dias (09 a 11/12/2026), um mês antes das datas-alvo. O app está em produção em
`https://gf.fabiocarlesso.com`, com login por senha e pelo Google (app OAuth publicado), e com 3 rodadas simuladas da
temporada 2026 (12 a 14/12/2026) para o grupo jogar.

O que falta até o lançamento, em ordem:

| # | O que falta | Tipo |
|---|---|---|
| [#12](https://github.com/FabioCarlesso/fantasygoalfather/issues/12) | Backup diário, alertas e uptime em produção (hoje o banco **não tem backup**) | ação manual + configuração |
| [#26](https://github.com/FabioCarlesso/fantasygoalfather/issues/26) | Grupo jogar as rodadas simuladas e registrar o feedback; conferir os pontos de cada rodada (`conferir-N.sql`) | ensaio |
| [#5](https://github.com/FabioCarlesso/fantasygoalfather/issues/5) | Votar as regras em aberto (`docs/REGRAS.md` §7) e as das reservas, durante a simulação | decisão do grupo |
| [#56](https://github.com/FabioCarlesso/fantasygoalfather/issues/56) | Landing page pública | código |
| [#55](https://github.com/FabioCarlesso/fantasygoalfather/issues/55) | Reservas por posição (antecipada da onda 8; confirmar com o grupo na #5) | código |
| [#6](https://github.com/FabioCarlesso/fantasygoalfather/issues/6) / [#27](https://github.com/FabioCarlesso/fantasygoalfather/issues/27) | Contratar o plano pago da API-Football para 2027 e confirmar a cobertura da Série A 2027 | decisão + custo |
| [#27](https://github.com/FabioCarlesso/fantasygoalfather/issues/27) | Checklist: remover a simulação, religar a sincronização, carregar a temporada 2027 e abrir o mercado da rodada 1 | operação |
| [#35](https://github.com/FabioCarlesso/fantasygoalfather/issues/35) | Teste do app no celular com pelo menos 3 pessoas do grupo (cabe no ensaio) | ensaio |

Fechadas nesta revisão por já cumprirem os critérios: #9 (login com Google) e #20 (validação da pontuação).

## Onda 0 – Fundação (até 13/12/2026)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#1](https://github.com/FabioCarlesso/fantasygoalfather/issues/1) | Criar esqueleto do backend Spring Boot | — | 🔴 caminho crítico |
| [#2](https://github.com/FabioCarlesso/fantasygoalfather/issues/2) | Criar esqueleto do frontend React + Vite + TypeScript (PWA) | — | 🟠 lançamento (folga 2) |
| [#4](https://github.com/FabioCarlesso/fantasygoalfather/issues/4) | Arquivar os times do grupo e fazer backup do arquivo do Cartola | — | 🟠 lançamento (folga 1) |
| [#5](https://github.com/FabioCarlesso/fantasygoalfather/issues/5) | Fechar com o grupo as regras em aberto e documentar em docs/REGRAS.md | — | 🟠 lançamento (folga 1) |
| [#6](https://github.com/FabioCarlesso/fantasygoalfather/issues/6) | Spike: validar a API-Football para scouts da Série A | — | 🟠 lançamento (folga 1) |
| [#35](https://github.com/FabioCarlesso/fantasygoalfather/issues/35) | Definir identidade visual, design system, fluxos, wireframes e protótipos | — | 🟠 lançamento (folga 2) |
| [#3](https://github.com/FabioCarlesso/fantasygoalfather/issues/3) | Definir convenções do repositório e templates de issue/PR | — | ⚪ |

## Onda 1 – Plataforma (até 19/12/2026)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#10](https://github.com/FabioCarlesso/fantasygoalfather/issues/10) | Modelar o catálogo: temporada, rodada, clube, atleta e partida | #1 | 🔴 caminho crítico |
| [#8](https://github.com/FabioCarlesso/fantasygoalfather/issues/8) | Publicar backend, frontend e Postgres no Railway com deploy contínuo | #1, #2 | 🟠 lançamento (folga 4) |
| [#9](https://github.com/FabioCarlesso/fantasygoalfather/issues/9) | Implementar login com Google e acesso restrito ao grupo | #1, #2, #35 | 🟠 lançamento (folga 2) |
| [#11](https://github.com/FabioCarlesso/fantasygoalfather/issues/11) | Criar tabela de regras de pontuação e configuração da liga | #1, #5 | 🟠 lançamento (folga 1) |
| [#7](https://github.com/FabioCarlesso/fantasygoalfather/issues/7) | Configurar CI no GitHub Actions para backend e frontend | #1, #2 | ⚪ |
| [#37](https://github.com/FabioCarlesso/fantasygoalfather/issues/37) | Criar o layout responsivo do app (celular e web) | #2, #35 | 🟠 lançamento (folga 3) |
| [#42](https://github.com/FabioCarlesso/fantasygoalfather/issues/42) | Implementar login com usuário e senha, admin inicial e gestão de usuários | #9, #37 | 🟠 lançamento (folga 2) |

## Onda 2 – Integrações e motor (até 27/12/2026)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#13](https://github.com/FabioCarlesso/fantasygoalfather/issues/13) | Sincronizar clubes, elencos e tabela de jogos via API-Football | #10, #6 | 🔴 caminho crítico |
| [#15](https://github.com/FabioCarlesso/fantasygoalfather/issues/15) | Importar o arquivo do Cartola 2026 como base de atletas e preços iniciais | #10, #4 | 🔴 caminho crítico |
| [#12](https://github.com/FabioCarlesso/fantasygoalfather/issues/12) | Configurar logs, alertas de jobs e backup do banco | #8 | 🟠 lançamento (folga 4) |
| [#14](https://github.com/FabioCarlesso/fantasygoalfather/issues/14) | Implementar o motor de pontuação de atletas, técnicos e times | #10, #11 | 🟠 lançamento (folga 1) |

## Onda 3 – Scouts e mercado (até 03/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#16](https://github.com/FabioCarlesso/fantasygoalfather/issues/16) | Ingerir estatísticas por partida e converter em scouts | #13 | 🔴 caminho crítico |
| [#17](https://github.com/FabioCarlesso/fantasygoalfather/issues/17) | Criar API de mercado com preços, médias e status dos atletas | #15 | 🔴 caminho crítico |

## Onda 4 – Ciclo da rodada e escalação (até 10/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#18](https://github.com/FabioCarlesso/fantasygoalfather/issues/18) | Implementar o ciclo da rodada e os jobs agendados | #16, #14 | 🔴 caminho crítico |
| [#19](https://github.com/FabioCarlesso/fantasygoalfather/issues/19) | Criar API de times e escalação com orçamento e capitão | #17, #9, #42 | 🔴 caminho crítico |
| [#20](https://github.com/FabioCarlesso/fantasygoalfather/issues/20) | Validar a pontuação da API-Football contra o Cartola em temporada passada | #16, #14 | ⚪ |

## Onda 5 – Experiência do jogo (até 18/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#21](https://github.com/FabioCarlesso/fantasygoalfather/issues/21) | Criar telas de mercado e escalação | #19, #35, #37 | 🔴 caminho crítico |
| [#22](https://github.com/FabioCarlesso/fantasygoalfather/issues/22) | Criar painel administrativo da rodada e de scouts | #18, #9, #35, #42 | 🔴 caminho crítico |
| [#23](https://github.com/FabioCarlesso/fantasygoalfather/issues/23) | Implementar a valorização de preços após cada rodada | #18, #17 | 🔴 caminho crítico |
| [#24](https://github.com/FabioCarlesso/fantasygoalfather/issues/24) | Criar liga de pontos corridos com ranking da rodada e geral | #19, #18, #35, #37 | 🔴 caminho crítico |
| [#25](https://github.com/FabioCarlesso/fantasygoalfather/issues/25) | Exibir parciais ao vivo durante a rodada | #18, #19, #35, #37 | 🔴 caminho crítico |

## Onda 6 – Ensaio geral (até 23/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#26](https://github.com/FabioCarlesso/fantasygoalfather/issues/26) | Fazer ensaio geral com a temporada simulada de 2026 e beta com o grupo | #24, #25, #22, #21, #23 | 🔴 caminho crítico |

O replay de 2024 previsto na #26 foi trocado pela temporada simulada com o arquivo do Cartola 2026
([SIMULACAO.md](SIMULACAO.md)): dados completos, preços reais e um gabarito oficial de pontos, sem gastar cota da API.

## Onda 7 – Lançamento (até 26/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#12](https://github.com/FabioCarlesso/fantasygoalfather/issues/12) | Configurar logs, alertas de jobs e backup do banco | #8 | 🔴 caminho crítico |
| [#56](https://github.com/FabioCarlesso/fantasygoalfather/issues/56) | Criar landing page pública do Goalfather | #35 | 🟠 lançamento |
| [#55](https://github.com/FabioCarlesso/fantasygoalfather/issues/55) | Implementar reservas por posição | #19, #14, #25, #5 | 🟠 lançamento (se o grupo aprovar) |
| [#27](https://github.com/FabioCarlesso/fantasygoalfather/issues/27) | Executar o checklist de lançamento para a rodada 1 de 2027 | #26, #12, #6 | 🔴 caminho crítico |

## Onda 8 – Pós-lançamento (até 28/02/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#28](https://github.com/FabioCarlesso/fantasygoalfather/issues/28) | Criar rankings e premiações por mês e por turno | #24, #5 | ⚪ |
| [#29](https://github.com/FabioCarlesso/fantasygoalfather/issues/29) | Implementar ligas mata-mata | #24, #5 | ⚪ |
| [#33](https://github.com/FabioCarlesso/fantasygoalfather/issues/33) | Implementar a reserva de luxo | #55 | ⚪ |

## Onda 9 – Extras (até 31/03/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#30](https://github.com/FabioCarlesso/fantasygoalfather/issues/30) | Enviar notificações de mercado fechando e rodada consolidada | #18, #8 | ⚪ |
| [#31](https://github.com/FabioCarlesso/fantasygoalfather/issues/31) | Criar página de atleta com histórico e estatísticas | #17 | ⚪ |
| [#32](https://github.com/FabioCarlesso/fantasygoalfather/issues/32) | Importar o histórico do grupo no Cartola e criar o Hall da fama | #24, #4 | ⚪ |

## Grafo de dependências

```mermaid
flowchart LR
  subgraph O0["Onda 0 – Fundação"]
    I1["#1 backend"]
    I2["#2 frontend"]
    I3["#3 convencoes"]
    I4["#4 backup"]
    I5["#5 regras-grupo"]
    I6["#6 spike-api"]
    I35["#35 design"]
  end
  subgraph O1["Onda 1 – Plataforma"]
    I7["#7 ci"]
    I8["#8 deploy"]
    I9["#9 auth"]
    I10["#10 catalogo"]
    I11["#11 regras-config"]
    I37["#37 layout-responsivo"]
    I42["#42 login-local"]
  end
  subgraph O2["Onda 2 – Integrações e motor"]
    I12["#12 observabilidade"]
    I13["#13 provedor-sync"]
    I14["#14 motor"]
    I15["#15 import-cartola"]
  end
  subgraph O3["Onda 3 – Scouts e mercado"]
    I16["#16 ingestao-scouts"]
    I17["#17 mercado-api"]
  end
  subgraph O4["Onda 4 – Ciclo da rodada e escalação"]
    I18["#18 ciclo-rodada"]
    I19["#19 escalacao-api"]
    I20["#20 validacao-pontuacao"]
  end
  subgraph O5["Onda 5 – Experiência do jogo"]
    I21["#21 front-mercado-escalacao"]
    I22["#22 admin"]
    I23["#23 valorizacao"]
    I24["#24 liga"]
    I25["#25 parciais"]
  end
  subgraph O6["Onda 6 – Ensaio geral"]
    I26["#26 ensaio-simulado"]
  end
  subgraph O7["Onda 7 – Lançamento"]
    I27["#27 go-live"]
    I55["#55 reservas"]
    I56["#56 landing"]
  end
  subgraph O8["Onda 8 – Pós-lançamento"]
    I28["#28 rankings-periodo"]
    I29["#29 mata-mata"]
    I33["#33 reserva-luxo"]
  end
  subgraph O9["Onda 9 – Extras"]
    I30["#30 notificacoes"]
    I31["#31 estatisticas"]
    I32["#32 hall-da-fama"]
  end
  I1 --> I7
  I2 --> I7
  I2 --> I37
  I35 --> I37
  I1 --> I8
  I2 --> I8
  I1 --> I9
  I2 --> I9
  I35 --> I9
  I9 --> I42
  I37 --> I42
  I1 --> I10
  I1 --> I11
  I5 --> I11
  I8 --> I12
  I10 --> I13
  I6 --> I13
  I10 --> I14
  I11 --> I14
  I10 --> I15
  I4 --> I15
  I13 --> I16
  I15 --> I17
  I16 --> I18
  I14 --> I18
  I17 --> I19
  I9 --> I19
  I42 --> I19
  I16 --> I20
  I14 --> I20
  I19 --> I21
  I35 --> I21
  I37 --> I21
  I18 --> I22
  I9 --> I22
  I42 --> I22
  I35 --> I22
  I18 --> I23
  I17 --> I23
  I19 --> I24
  I18 --> I24
  I35 --> I24
  I37 --> I24
  I37 --> I25
  I18 --> I25
  I19 --> I25
  I35 --> I25
  I24 --> I26
  I25 --> I26
  I22 --> I26
  I21 --> I26
  I23 --> I26
  I26 --> I27
  I12 --> I27
  I24 --> I28
  I24 --> I29
  I18 --> I30
  I8 --> I30
  I17 --> I31
  I24 --> I32
  I4 --> I32
  I6 --> I27
  I19 --> I55
  I14 --> I55
  I25 --> I55
  I5 --> I55
  I35 --> I56
  I55 --> I33
  classDef crit fill:#fdd,stroke:#d93f0b,stroke-width:2px
  class I1,I10,I13,I15,I16,I17,I18,I19,I21,I22,I23,I24,I25,I26,I27,I12 crit
  classDef feito fill:#dfd,stroke:#2e7d32
  class I1,I2,I3,I4,I7,I8,I9,I10,I11,I13,I14,I15,I16,I17,I18,I19,I20,I21,I22,I23,I24,I25,I37,I42 feito
```

## Caminho crítico

Até 11/12/2026 o caminho crítico era o código (cadeias de dados e de mercado, 8 ondas). Ele está entregue. O que
sobra até 27/01/2027 não é código, é **operação e decisão**:

1. **Operação:** #12 backup e alertas → #26 ensaio com o grupo → #27 checklist e abertura do mercado da rodada 1
2. **Dados de 2027:** #6 plano pago da API-Football → #27 religar a sincronização e carregar clubes, elencos e jogos de 2027
3. **Regras:** #5 votação → #55 reservas (se aprovadas) → #27

Prazo externo: a tabela do Brasileirão 2027 e os elencos só ficam completos na API perto da estreia. Reserve a semana
de 18 a 26/01/2027 para a carga e a conferência dos dados reais.

## Próximos passos

1. **Agora (antes da simulação, 12/12):** configurar o backup diário (#12). Divulgar o app ao grupo com o link e o
   cadastro de cada um.
2. **Durante a simulação (12 a 14/12):** lançar os scouts de cada rodada, conferir os pontos e coletar feedback (#26,
   #35). Votar as regras em aberto e as reservas (#5).
3. **Dezembro:** landing page (#56) e, se aprovadas, reservas por posição (#55). Alertas e uptime (#12).
4. **Janeiro:** contratar a API-Football (#6), checklist de lançamento (#27), carga dos dados de 2027 e estreia em 27/01.
5. **Depois do lançamento:** ondas 8 e 9, na ordem que o grupo preferir.

> **09/12/2026, após o protótipo da #35:** entrou a #37 (layout responsivo, onda 1, folga 3), que passa a ser dependência de #21, #24 e #25. Os escopos de #5, #7, #8, #11, #17, #18, #19, #21, #22, #24 e #25 foram atualizados. As ondas e o caminho crítico não mudaram.

> **10/12/2026, após o deploy no Railway:** entrou a #42 (login com usuário e senha, admin inicial e gestão de usuários, onda 1, folga 2), porque nem todos do grupo têm Gmail e o login só pelo Google travava o acesso em produção. Ela depende de #9 e #37 e passa a ser dependência de #19 e #22. Fica na onda 1, e não na 2, por urgência: as duas dependências já estão fechadas. As ondas e o caminho crítico não mudaram.

> **11/12/2026, revisão do roteiro (#57):** ondas 0 a 5 entregues. Entraram #55 (reservas por posição, antecipada
> para a onda 7 se o grupo aprovar), #56 (landing page, onda 7) e #57 (esta revisão). A #33 ficou só com a reserva de
> luxo e foi para a onda 8. O ensaio (#26) passou a usar a temporada simulada de 2026. A #12 entrou no caminho
> crítico (produção sem backup). #9 e #20 foram fechadas.

> Gerado a partir das dependências das issues. Se uma dependência mudar, atualize a issue e este documento.
