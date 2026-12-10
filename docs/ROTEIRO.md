# Roteiro de execução em ondas

Roteiro do [plano](PLANO.md) quebrado em **36 issues**, agrupadas em **ondas** pelas dependências entre elas.

## Como funciona o modelo de ondas

- **Onda = camada de dependência.** Uma issue fica na onda *n* quando sua dependência mais tardia está na onda *n − 1*. Tudo dentro da mesma onda é **independente e pode ser feito em paralelo**.
- **Ondas não são barreiras.** Uma issue pode começar assim que **as suas** dependências estiverem fechadas, mesmo que a onda anterior ainda tenha itens abertos. A milestone de cada onda marca a data-alvo, não a data de início.
- **Prioridade dentro da onda:** 🔴 caminho crítico (folga zero) → 🟠 necessária para o lançamento → ⚪ demais.
- **Folga** = quantas ondas a issue pode atrasar sem atrasar o lançamento de **27/01/2027** (1ª rodada do Brasileirão 2027).
- **Ondas 8 e 9** vêm depois do lançamento por prioridade, não por dependência.
- **Rastreamento:** cada issue tem a label `onda-N` e a milestone da onda. As labels `lancamento` e `caminho-critico` marcam a prioridade. O corpo de cada issue lista *Depende de*, *Desbloqueia* e *Pode rodar em paralelo com*.

## Visão geral

| Onda | Data-alvo | Foco | Issues | Paralelismo máx. |
|---|---|---|---|---|
| **Onda 0 – Fundação** | 13/12/2026 | Bases independentes: esqueletos, design, backup urgente, spike de dados e regras do grupo | #1 #2 #3 #4 #5 #6 #35 | 7 |
| **Onda 1 – Plataforma** | 19/12/2026 | CI, deploy, login, catálogo, regras configuráveis, layout responsivo e gestão de usuários | #7 #8 #9 #10 #11 #37 #42 | 7 |
| **Onda 2 – Integrações e motor** | 27/12/2026 | Sincronização com a API-Football, motor de pontuação, importação do Cartola e observabilidade | #12 #13 #14 #15 | 4 |
| **Onda 3 – Scouts e mercado** | 03/01/2027 | Ingestão de scouts e API de mercado | #16 #17 | 2 |
| **Onda 4 – Ciclo da rodada e escalação** | 10/01/2027 | Automação da rodada, escalação e validação da pontuação | #18 #19 #20 | 3 |
| **Onda 5 – Experiência do jogo** | 18/01/2027 | Telas de mercado e escalação, admin, valorização, liga e parciais | #21 #22 #23 #24 #25 | 5 |
| **Onda 6 – Ensaio geral** | 23/01/2027 | Replay da temporada 2024 com o grupo | #26 | 1 |
| **Onda 7 – Lançamento** | 26/01/2027 | Checklist e abertura do mercado da rodada 1 (estreia 27/01/2027) | #27 | 1 |
| **Onda 8 – Pós-lançamento** | 28/02/2027 | Rankings por mês e turno e mata-mata | #28 #29 | 2 |
| **Onda 9 – Extras** | 31/03/2027 | Notificações, estatísticas, Hall da fama e reserva de luxo | #30 #31 #32 #33 | 4 |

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
| [#26](https://github.com/FabioCarlesso/fantasygoalfather/issues/26) | Fazer ensaio geral com replay da temporada 2024 e beta com o grupo | #24, #25, #22, #21, #23 | 🔴 caminho crítico |

## Onda 7 – Lançamento (até 26/01/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#27](https://github.com/FabioCarlesso/fantasygoalfather/issues/27) | Executar o checklist de lançamento para a rodada 1 de 2027 | #26, #12 | 🔴 caminho crítico |

## Onda 8 – Pós-lançamento (até 28/02/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#28](https://github.com/FabioCarlesso/fantasygoalfather/issues/28) | Criar rankings e premiações por mês e por turno | #24 | ⚪ |
| [#29](https://github.com/FabioCarlesso/fantasygoalfather/issues/29) | Implementar ligas mata-mata | #24 | ⚪ |

## Onda 9 – Extras (até 31/03/2027)

| # | Issue | Depende de | Prioridade |
|---|---|---|---|
| [#30](https://github.com/FabioCarlesso/fantasygoalfather/issues/30) | Enviar notificações de mercado fechando e rodada consolidada | #18, #8 | ⚪ |
| [#31](https://github.com/FabioCarlesso/fantasygoalfather/issues/31) | Criar página de atleta com histórico e estatísticas | #17 | ⚪ |
| [#32](https://github.com/FabioCarlesso/fantasygoalfather/issues/32) | Importar o histórico do grupo no Cartola e criar o Hall da fama | #24, #4 | ⚪ |
| [#33](https://github.com/FabioCarlesso/fantasygoalfather/issues/33) | Implementar a reserva de luxo | #19, #14 | ⚪ |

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
    I26["#26 replay-2024"]
  end
  subgraph O7["Onda 7 – Lançamento"]
    I27["#27 go-live"]
  end
  subgraph O8["Onda 8 – Pós-lançamento"]
    I28["#28 rankings-periodo"]
    I29["#29 mata-mata"]
  end
  subgraph O9["Onda 9 – Extras"]
    I30["#30 notificacoes"]
    I31["#31 estatisticas"]
    I32["#32 hall-da-fama"]
    I33["#33 reserva-luxo"]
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
  I19 --> I33
  I14 --> I33
  classDef crit fill:#fdd,stroke:#d93f0b,stroke-width:2px
  class I1,I10,I13,I15,I16,I17,I18,I19,I21,I22,I23,I24,I25,I26,I27 crit
```

## Caminho crítico

Duas cadeias têm o mesmo comprimento (8 ondas) e nenhuma folga:

1. **Dados:** #1 backend → #10 catalogo → #13 provedor-sync → #16 ingestao-scouts → #18 ciclo-rodada → #24 liga → #26 replay-2024 → #27 go-live
2. **Mercado:** #1 backend → #10 catalogo → #15 import-cartola → #17 mercado-api → #19 escalacao-api → #21 front-mercado-escalacao → #26 replay-2024 → #27 go-live

As issues #1 (esqueleto do backend) e #10 (catálogo) são o gargalo inicial: tudo passa por elas. **Comece por elas** e, em paralelo, pelas urgentes sem dependência: #4 (backup antes de a API do Cartola sair do ar) e #6 (spike da API-Football).

## Sugestão de alocação com 2–3 pessoas

- **Trilha backend/dados:** #1 → #10 → #13 → #16 → #18
- **Trilha regras/mercado:** #5 → #11 → #14 → #15 → #17 → #19
- **Trilha design/front/infra:** #35 → #2 → #37 → #8 → #7 → #9 → #42 → #12 → #21
- **Onda 5** é a mais larga (5 issues em paralelo): todas as trilhas convergem para liga, admin, valorização, parciais e telas.

> **09/12/2026, após o protótipo da #35:** entrou a #37 (layout responsivo, onda 1, folga 3), que passa a ser dependência de #21, #24 e #25. Os escopos de #5, #7, #8, #11, #17, #18, #19, #21, #22, #24 e #25 foram atualizados. As ondas e o caminho crítico não mudaram.

> **10/12/2026, após o deploy no Railway:** entrou a #42 (login com usuário e senha, admin inicial e gestão de usuários, onda 1, folga 2), porque nem todos do grupo têm Gmail e o login só pelo Google travava o acesso em produção. Ela depende de #9 e #37 e passa a ser dependência de #19 e #22. Fica na onda 1, e não na 2, por urgência: as duas dependências já estão fechadas. As ondas e o caminho crítico não mudaram.

> Gerado a partir das dependências das issues. Se uma dependência mudar, atualize a issue e este documento.
