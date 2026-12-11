# Backend — fantasygoalfather

API REST do fantasygoalfather em **Spring Boot 3.5 / Java 21**, com PostgreSQL e Flyway.

## Pré-requisitos

- JDK 21
- Docker com Docker Compose v2 (banco local e testes com Testcontainers)
- Não é preciso instalar Maven: use o wrapper `./mvnw` (fixado no Maven 3.9.16).

## Rodando localmente

```bash
# 1. Na raiz do repositório, suba o PostgreSQL
docker compose up -d

# 2. Em backend/, rode a aplicação (perfil "local" é o padrão)
cd backend
./mvnw spring-boot:run
```

- Health check: <http://localhost:8080/actuator/health>
- Swagger UI: <http://localhost:8080/swagger-ui/index.html>
- OpenAPI (JSON): <http://localhost:8080/v3/api-docs>

Para parar o banco: `docker compose down` (os dados ficam no volume `postgres-data`; use `-v` para apagá-los).

## Testes

```bash
./mvnw verify
```

Os testes de integração sobem um PostgreSQL 17 descartável via Testcontainers, então o Docker precisa
estar rodando (o banco do docker-compose **não** é usado). A configuração compartilhada fica em
`src/test/java/com/fantasygoalfather/TestcontainersConfiguration.java`.

## Perfis e variáveis de ambiente

| Perfil  | Arquivo                  | Uso                                                       |
|---------|--------------------------|-----------------------------------------------------------|
| (todos) | `application.yml`        | Configuração comum (JPA `validate`, Flyway, Actuator...)  |
| `local` | `application-local.yml`  | Padrão. Banco do `docker-compose.yml` em `localhost:5432` |
| `test`  | `application-test.yml`   | Testes; datasource vem do Testcontainers                  |
| `prod`  | `application-prod.yml`   | Railway; ative com `SPRING_PROFILES_ACTIVE=prod`          |

| Variável                                                   | Perfil | Padrão                 | Descrição                                   |
|------------------------------------------------------------|--------|------------------------|---------------------------------------------|
| `PORT`                                                     | todos  | `8080`                 | Porta HTTP (o Railway injeta)               |
| `SPRING_PROFILES_ACTIVE`                                   | todos  | `local`                | Perfil ativo                                |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`  | local  | `localhost`, `5432`, `fantasy`... | Conexão com o Postgres local     |
| `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER`, `PGPASSWORD`   | prod   | — (`PGPORT`=5432)      | Injetadas pelo Postgres do Railway          |
| `DB_POOL_SIZE`                                             | prod   | `3`                    | Tamanho máximo do pool Hikari               |
| `DB_POOL_MIN_IDLE`                                         | prod   | `1`                    | Conexões ociosas mantidas no pool Hikari    |
| `TOMCAT_THREADS_MAX`, `TOMCAT_THREADS_MIN`                 | prod   | `20`, `2`              | Threads máximas e mínimas ociosas do Tomcat |
| `JAVA_OPTS`                                                | imagem | ver `Dockerfile`       | Opções da JVM na imagem Docker (heap, GC...). Ver `docs/OPERACAO.md`, seção 8 |
| `SPRINGDOC_ENABLED`                                        | prod   | `true`                 | Liga/desliga Swagger UI e `/v3/api-docs`    |
| `APP_CORS_ALLOWED_ORIGINS`                                 | todos  | `http://localhost:5173,http://localhost:4173` | Origens autorizadas a chamar o backend direto (CORS) |
| `APP_ADMIN_USUARIO`, `APP_ADMIN_SENHA`                     | todos  | vazio                  | Primeiro ADMIN (login com senha), criado na subida se a liga ainda não tem nenhum ADMIN. Só vale na criação |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`                 | todos  | vazio (Google desligado) | OAuth client do Google. Opcional: sem ele só há login com usuário e senha |
| `APP_ADMIN_EMAILS`                                         | todos  | vazio                  | E-mails que entram como ADMIN pelo Google, mesmo sem cadastro (separados por vírgula) |
| `APP_URL_PUBLICA`                                          | todos  | vazio (origem da requisição) | Endereço do front usado nos links de ativação |
| `API_FOOTBALL_KEY`                                         | todos  | vazio (só cache)       | Chave da API-Football. Sem ela, nenhuma chamada real: a sincronização usa só o cache `api_resposta` |
| `API_FOOTBALL_TEMPORADA`                                   | todos  | `2024`                 | Temporada sincronizada (o plano grátis só dá 2022–2024) |
| `API_FOOTBALL_LIMITE_DIARIO`, `API_FOOTBALL_RESERVA`       | todos  | `100`, `20`            | Cota diária do plano e requisições guardadas para jobs críticos |
| `API_FOOTBALL_INTERVALO_MINIMO`                            | todos  | `7s`                   | Espera mínima entre chamadas reais (~10 req/min no Free) |
| `API_FOOTBALL_SYNC_CRON`                                   | todos  | `0 0 6 * * *`          | Horário da sincronização diária (Brasília); `-` desliga |
| `API_FOOTBALL_BACKFILL_CRON`                               | todos  | `-` (desligado)        | Horário do backfill de scouts da temporada (Brasília), ex. `0 30 3 * * *` |
| `API_FOOTBALL_BACKFILL_ORCAMENTO`                          | todos  | `80`                   | Requisições por dia (UTC) que o backfill de scouts pode gastar |
| `APP_CARTOLA_CSV_DIR`                                      | todos  | `../data/cartola/2026/csv` | Diretório com `clubes.csv` e `atletas_fim_temporada.csv` do Cartola 2026 (relativo a `backend/`) |
| `APP_CICLO_JOBS`                                           | todos  | `true`                 | Liga os jobs do ciclo da rodada (fechamento, apuração, consolidação). Ver "Ciclo da rodada" |
| `APP_CICLO_INTERVALO_FECHAMENTO`                           | todos  | `1m`                   | Intervalo do job que fecha o mercado e inicia a apuração no horário (só consulta o banco) |
| `APP_CICLO_INTERVALO_APURACAO`                             | todos  | `15m`                  | Intervalo do job de apuração (status, scouts, parciais, consolidação e abertura) |
| `APP_CICLO_TEMPORADA`                                      | todos  | vazio (temporada atual) | Ano da temporada em que o ciclo roda (ex.: `2024` no replay, #26) |
| `APP_CICLO_VALIDADE_STATUS`                                | todos  | `1h`                   | Cache da consulta de status da rodada na apuração: no máximo 1 requisição por intervalo |
| `APP_CICLO_AGUARDAR_CONFIRMACAO`                           | todos  | `false`                | `true`: só consolida depois da confirmação dos scouts (~24 h após cada jogo) |
| `APP_ALERTAS_WEBHOOK_URL`                                  | todos  | vazio (só log)         | Webhook do Discord para os alertas |
| `APP_ALERTAS_TELEGRAM_TOKEN`, `APP_ALERTAS_TELEGRAM_CHAT_ID` | todos | vazio (só log)        | Bot do Telegram para os alertas |
| `APP_ALERTAS_PREFIXO`                                      | todos  | `goalfather`           | Prefixo dos alertas (identifica o ambiente) |
| `APP_ALERTAS_COTA_PERCENTUAL`                              | todos  | `80`                   | Percentual da cota diária da API-Football que dispara o alerta |
| `APP_OBSERVABILIDADE_VERIFICACOES`                         | todos  | `true`                 | Verificação periódica de jobs atrasados e da cota |
| `APP_OBSERVABILIDADE_INTERVALO`                            | todos  | `5m`                   | Intervalo entre as verificações (`15m`, `2h` ou `PT15M`; precisa ser positivo). Ver `docs/OPERACAO.md`, seção 4 |
| `APP_OBSERVABILIDADE_ATRASO_INICIAL`                       | todos  | `1m`                   | Espera entre a subida e a primeira verificação (`0s` ou mais) |

Veja também o `.env.example` na raiz.

## Banco de dados

- O schema é versionado **só** pelo Flyway em `src/main/resources/db/migration` (`V1__baseline.sql`, `V2__...`).
- O Hibernate roda com `ddl-auto=validate`: ele nunca altera o banco, apenas confere se as entidades batem com o schema.
- `open-in-view` está desligado; carregue o que precisar dentro da camada de serviço/transação.

## Endpoints

Todos exigem usuário autenticado; `/api/admin/**` exige o papel `ADMIN`. O parâmetro opcional
`temporada` (ano) vale a temporada atual quando omitido. Detalhes no Swagger.

| Método | Rota | Descrição |
|---|---|---|
| GET | `/api/rodadas` | Rodadas da temporada (paginado, ordenado por número) |
| GET | `/api/rodadas/atual` | Primeira rodada não consolidada (ou a última, no fim da temporada) |
| GET | `/api/rodadas/{numero}/partidas` | Partidas da rodada (paginado) |
| GET | `/api/clubes` | Clubes (paginado) |
| GET | `/api/atletas?clube=&posicao=&status=` | Atletas com filtros opcionais (paginado) |
| GET | `/api/mercado?posicao=&clube=&status=&precoMin=&precoMax=&rodada=` | Atletas com preço da rodada (paginado; padrão `sort=preco,desc`). Ver "Mercado" abaixo |
| GET | `/api/mercado/status` | Rodada atual, status, se está aberto e horário de fechamento do mercado |
| GET/PUT | `/api/times/meu` | Meu time com o patrimônio / cria (201) ou edita (200) nome e escudo. Ver "Times e escalação" |
| GET/PUT | `/api/times/meu/escalacao` | Minha escalação na rodada atual / salva a escalação (422 com os erros, 423 com o mercado fechado) |
| GET | `/api/times/{id}` | Time pelo ID, com o patrimônio |
| GET | `/api/times/{id}/rodadas/{numero}` | Escalação do time na rodada (a dos outros só com o mercado da rodada fechado) |
| GET | `/api/ligas` | Ligas de que participo. Ver "Ligas" |
| GET | `/api/ligas/{id}/ranking?rodada=` | Classificação geral e da rodada (padrão: a última consolidada) |
| GET | `/api/ligas/{id}/destaques?rodada=` | Mito, maior pontuador e mais escalados da rodada |
| GET/POST | `/api/ligas/convites/{token}` e `.../entrar` | Vê / aceita o convite de uma liga |
| GET/POST/PUT | `/api/admin/ligas` e `/{id}` | ADMIN: lista, cria e edita ligas |
| POST/DELETE | `/api/admin/ligas/{id}/convite` | ADMIN: gera (troca) / revoga o link de convite |
| GET/POST/DELETE | `/api/admin/ligas/{id}/membros` (`/{usuarioId}`) | ADMIN: lista, inclui e remove participantes |
| GET | `/api/parciais?liga=` | Parciais: meu time e a classificação da liga com a rodada somada. Ver "Parciais" |
| GET | `/api/parciais/atletas` | Atletas que pontuaram na rodada, com os scouts |
| GET | `/api/parciais/times/{id}` | Parcial do time de um participante |
| GET | `/api/rodadas/ciclo` | Ciclo da rodada atual: status, fechamento, horários de cada passo e partidas apuradas (ver "Ciclo da rodada") |
| GET | `/api/regras` | Configuração do jogo, pesos dos scouts e esquemas com vagas por posição |
| PUT | `/api/admin/regras/config` | ADMIN: altera os parâmetros do jogo |
| PUT | `/api/admin/regras/scouts/{codigo}` | ADMIN: altera descrição, peso e posições de um scout |
| POST | `/api/admin/cartola-2026/importacao` | ADMIN: importa o arquivo do Cartola 2026 e roda o vínculo automático (ver abaixo) |
| POST | `/api/admin/cartola-2026/vinculos/automatico` | ADMIN: roda o vínculo automático de novo, sem reler os CSVs |
| GET | `/api/admin/cartola-2026/vinculos` | ADMIN: relatório do vínculo (números, clubes e pendentes) |
| PUT/DELETE | `/api/admin/cartola-2026/atletas/{cartolaId}/vinculo` | ADMIN: vincula (`{"atletaId": 123}`) ou desvincula um atleta do Cartola |
| PUT | `/api/admin/cartola-2026/clubes/{clubeCartolaId}/vinculo` | ADMIN: vincula um clube do Cartola a um clube do catálogo (`{"clubeId": 7}`) |

**Paginação:** `?page=0&size=20&sort=campo,asc` (máximo de 200 por página). Resposta:
`{"content": [...], "page": {"size", "number", "totalElements", "totalPages"}}`.

**Regras:** os seeds da `V3__regras.sql` seguem `docs/REGRAS.md`, e o teste
`RegrasSeedContraDocumentoTests` lê o documento e falha se os dois divergirem. Alterações feitas pelo ADMIN
valem para os cálculos seguintes, sem deploy.

## Arquivo do Cartola 2026 (#15)

Os preços, médias, jogos e scouts acumulados do fim de 2026 (`atletas_fim_temporada.csv`) vão para a tabela
`atleta_cartola_2026`, base dos preços iniciais de 2027. Cada atleta do Cartola é vinculado a um atleta do
catálogo (o que a sincronização da API-Football criou).

Como rodar (logado como ADMIN, por exemplo pelo Swagger em `/swagger-ui.html`):

1. Restaure o arquivo em `data/cartola/2026` (ver [scripts/README.md](../scripts/README.md)) e suba o backend a
   partir de `backend/` (ou aponte `APP_CARTOLA_CSV_DIR` para o diretório `csv/`).
2. Sincronize clubes e elencos da API-Football, para haver atletas no catálogo a vincular.
3. `POST /api/admin/cartola-2026/importacao` sem corpo lê os CSVs do diretório. Sem o arquivo no servidor
   (ex.: produção), envie os dois arquivos em `multipart/form-data`, nas partes `clubes` e `atletas`.
4. Confira `GET /api/admin/cartola-2026/vinculos` e resolva os pendentes.

- **Idempotente:** rodar de novo atualiza as linhas pelo `atleta_id` do Cartola e preserva os vínculos
  (automáticos e manuais). Só os pendentes passam de novo pelo vínculo automático.
- **Vínculo automático:** primeiro o clube (nome por extenso conhecido da Série A 2026, nome do
  `clubes.csv` ou sigla), gravado em `mapeamento_externo` (`CLUBE`, `CARTOLA`). Depois, dentro do clube, o
  atleta pelo apelido ou nome normalizados (minúsculas, sem acentos); se não houver igualdade, aceita nomes
  com pelo menos duas palavras na mesma ordem, com iniciais ("E. Brítez" ↔ "Emanuel Fermín Brítez"). Só
  vincula quando o par é único nos dois sentidos; havendo mais de um candidato, desempata pela posição
  (G/D/M/F). O vínculo fica em `atleta_cartola_2026.atleta_id` e em `mapeamento_externo` (`ATLETA`, `CARTOLA`).
- **Posição:** ao vincular, a posição do atleta do catálogo passa a ser a do Cartola (corrige LAT × ZAG, que a
  API-Football chama de "Defender").
- **Pendentes:** `GET /api/admin/cartola-2026/vinculos` traz o percentual vinculado dos dois lados (do arquivo
  e dos atletas do catálogo com clube, que é o critério de aceite de 90%), os atletas do Cartola pendentes com
  o motivo (`CLUBE_SEM_VINCULO` ou `SEM_CORRESPONDENTE`) e os atletas do catálogo sem vínculo. Resolva com os
  endpoints de vínculo manual de clube e de atleta e rode `POST .../vinculos/automatico`.

## Mercado (#17)

Pacote `mercado`. Preço, variação, média, jogos e pontos de cada atleta por rodada ficam em `atleta_rodada`
(única por atleta × rodada): a linha da rodada N tem o preço para comprar na rodada N, a variação em relação à
anterior, a média e os jogos acumulados até a rodada anterior e, depois da consolidação (#18), os pontos feitos
na rodada N. A abertura da rodada cria a linha da seguinte, e a valorização (#23) calcula o preço dela.

- **`GET /api/mercado`** (logado): atletas **com clube** e preço, numa única consulta com joins (sem N+1) e o
  total pela mesma consulta (`COUNT(*) OVER ()`). Filtros combináveis: `posicao` (código), `clube` (ID), `status`,
  `precoMin` e `precoMax`. Ordenação `?sort=campo,dir` (pode repetir): `preco`, `variacao`, `media`, `jogos`,
  `pontos` (última pontuação), `nome`, `clube`, `posicao`, `status`; desempata por apelido. Campo desconhecido: 400.
  Paginação como no catálogo (máximo de 200 por página). Cada item traz `preco`, `variacao`, `media`, `jogos`,
  `ultimaPontuacao` (pontos na rodada anterior), `status` + `statusOrigem`, o clube e o `confronto` da rodada
  (`adversario`, `mandante`, `dataHora`). Padrão: rodada atual (a primeira não consolidada); `?rodada=N` escolhe
  outra. Se a rodada ainda não tem preços (valorização pendente), valem os da última rodada anterior que tem.
- **`GET /api/mercado/status`** (logado): `temporada`, `rodada`, `status` da rodada, `aberto` (ABERTO e antes do
  fechamento), `fechamentoMercado` e `agora` (relógio do servidor, para a contagem regressiva). Sem horário
  gravado na rodada, o fechamento é calculado (`fechamentoCalculado: true`): `minutos_fechamento_mercado` (config
  do jogo) antes do 1º jogo válido da rodada (adiados e cancelados não contam), como em `docs/REGRAS.md` §4.
- **Preços iniciais** (`POST /api/admin/mercado/precos-iniciais`): preço da rodada 1 para todos os atletas com
  clube. Quem está vinculado ao arquivo do Cartola 2026 (#15) entra com o preço final, a média e os jogos de lá;
  os novos, com o preço da **faixa da posição** (`faixa_preco_inicial`, por temporada), média 0 e 0 jogos.
  Idempotente (um `INSERT ... ON CONFLICT`): rodar de novo atualiza as mesmas linhas e dá preço a quem foi
  vinculado ou ganhou clube depois. Só com o mercado da rodada 1 aberto (409 depois). A resposta traz o custo de
  um time de medianos em cada esquema (`timeMediano`) e se cabe nas cartoletas iniciais.
- **Faixa padrão** (seed da `V10__mercado.sql`): percentil 25 do preço final de 2026 da posição entre os atletas
  com pelo menos 1 jogo (`atletas_fim_temporada.csv`): GOL 5,11 · LAT 4,35 · ZAG 4,27 · MEI 3,27 · ATA 3,12 ·
  TEC 8,72. O novato entra barato, mas acima do piso de C$ 1 de quem não jogou. Com o arquivo real, um time de
  medianos custa C$ 57,60–61,14 (todos os atletas), até C$ 68,00 (quem jogou) e até C$ 80,66 (só prováveis),
  sempre abaixo das C$ 100; o top 10% custa C$ 104–119. Editável pelo ADMIN.
- **Status** (`atleta.status` + `atleta.status_origem`): o status vale para o mercado aberto (só há um por vez),
  por isso fica no atleta e não por rodada. `AUTOMATICO` é o padrão ("provável") e o que vem da API-Football;
  `MANUAL` é a edição do ADMIN: nada automático a sobrescreve **até a abertura da rodada seguinte**, quando o
  atleta volta ao automático (`atleta.status_manual_rodada_id` guarda a rodada em que foi dada). Antes disso, o
  ADMIN devolve com `DELETE .../status`: volta a "provável", ou a "suspenso" se cumpre suspensão na rodada (uma
  nova atualização dos contundidos, servida do cache, reaplica a lista).
- **Contundidos** (`StatusAtletaService.atualizarContundidos(rodada)`, job `contundidos-api-football` no
  `MonitorJobs`): `GET /injuries?league=71&season=S` (uma requisição para a liga inteira, pelo `ApiFootballCliente`,
  cache de 20 h em `app.api-football.validade.lesoes` e `QuotaGuard` com prioridade de sincronização). Só contam
  os desfalques das partidas da rodada (via `mapeamento_externo` `PARTIDA`/`API_FOOTBALL`), com o jogador mapeado
  (`ATLETA`/`API_FOOTBALL`): viram `CONTUNDIDO` (origem automática), salvo status manual; contundidos automáticos
  que saíram da lista voltam a `PROVAVEL`. Desfalques por suspensão ("Suspended", cartões) são ignorados: o
  suspenso é contado pelos cartões na consolidação (#18). Sem cota, responde `ADIADA` sem mudar nada. O ciclo da
  rodada (#18) chama o método na abertura do mercado de cada rodada; o ADMIN também dispara pelo endpoint.

| Endpoint | Acesso | Descrição |
|---|---|---|
| `POST /api/admin/mercado/precos-iniciais?temporada=` | ADMIN | Define os preços da rodada 1 (Cartola 2026 + faixa) |
| `GET /api/admin/mercado/faixas-preco-inicial?temporada=` | ADMIN | Preço inicial dos novos por posição |
| `PUT /api/admin/mercado/faixas-preco-inicial/{posicao}` | ADMIN | Altera a faixa de uma posição (`{"preco": 4.5}`) |
| `GET /api/admin/mercado/atletas?clube=&posicao=&status=&origem=&busca=` | ADMIN | Atletas com o status e a origem (paginado) |
| `PUT /api/admin/mercado/atletas/{id}/status` | ADMIN | Status manual (`{"status": "DUVIDA"}`), que prevalece até a próxima rodada |
| `DELETE /api/admin/mercado/atletas/{id}/status` | ADMIN | Devolve o atleta ao automático ("provável" ou "suspenso") |
| `POST /api/admin/mercado/contundidos?temporada=&rodada=` | ADMIN | Atualiza os contundidos pela API-Football (padrão: rodada atual) |

## Times e escalação (#19)

Pacote `escalacao` (migration `V12__escalacao.sql`):

| Tabela | Conteúdo |
|---|---|
| `time` | Um por usuário (`usuario_id` único), de uma temporada para a outra. `nome` único sem diferenciar maiúsculas, `escudo` livre (URL ou identificador) |
| `escalacao` | Uma por time × rodada: `esquema_id`, `capitao_id` e `copiada` (repetida automaticamente da rodada anterior) |
| `escalacao_atleta` | Atletas da escalação com o `preco_compra` |
| `escalacao_reserva` | Reservas por posição (#55), fora do custo; `substituiu_id` = titular em cujo lugar o reserva entrou, gravado na consolidação; `luxo` = reserva de luxo (#33), no máximo um por escalação |
| `time_rodada` | Resultado consolidado do time na rodada: `pontos`, `patrimonio` (depois da rodada) e `valor_time` |

- **Patrimônio:** para escalar na rodada N vale o `time_rodada.patrimonio` da última rodada consolidada da
  temporada antes de N; sem nenhuma, `cartoletas_iniciais` da config do jogo. `GET /api/times/meu` mostra o
  patrimônio atual (o da última rodada consolidada).
- **Preço de compra:** o preço do atleta no mercado da rodada (`MercadoService.precos`: os da própria rodada ou,
  sem preços ainda, os da última rodada que tem, como no `GET /api/mercado`). Como no Cartola, manter um atleta
  equivale a vender e recomprar pelo preço atual: todo salvamento grava o preço atual de todos os atletas, e o
  custo (Σ preços atuais) não pode passar do patrimônio.
- **Salvar** (`PUT /api/times/meu/escalacao`, `{"esquema": "4-3-3", "atletas": [ids], "capitao": id, "reservas": [ids], "reservaLuxo": id}`, `reservas` e `reservaLuxo` opcionais): sempre
  na rodada atual e só com o mercado aberto (`MercadoService.mercadoAberto`: status `ABERTO` e antes do
  fechamento gravado ou calculado, pelo relógio injetável). Fechado: **423** com `codigo` `MERCADO_FECHADO`.
  Regras violadas: **422** com **todos** os erros de uma vez em `erros`:

  ```json
  {"title": "Escalação inválida", "status": 422, "codigo": "ESCALACAO_INVALIDA",
   "erros": [{"codigo": "ESQUEMA_POSICAO", "vaga": "ZAG", "atletaId": 123, "mensagem": "O esquema 4-3-3 tem 2 vaga(s) de ZAG; Fulano sobra"}]}
  ```

  | Código | Regra | `vaga` / `atletaId` |
  |---|---|---|
  | `ESQUEMA_INVALIDO` | O esquema não existe | — |
  | `ESQUEMA_POSICAO` | Jogadores da posição ≠ vagas do esquema | posição; o atleta excedente (os últimos enviados) ou nulo se falta |
  | `TECNICO_UNICO` | Exatamente 1 técnico | `TEC`; o técnico excedente |
  | `ATLETA_INEXISTENTE` | ID desconhecido | atleta |
  | `ATLETA_REPETIDO` | Mesmo atleta duas vezes | posição e atleta |
  | `ATLETA_SEM_CLUBE` | Atleta sem clube na Série A | posição e atleta |
  | `ATLETA_SEM_PRECO` | Atleta sem preço no mercado da rodada | posição e atleta |
  | `PATRIMONIO_INSUFICIENTE` | Custo > patrimônio | — |
  | `CAPITAO_AUSENTE` | Capitão não informado | — |
  | `CAPITAO_FORA_DO_TIME` | Capitão não está entre os escalados | posição e atleta |
  | `CAPITAO_TECNICO` | Técnico como capitão | `TEC` e atleta |
  | `ATLETA_INDISPONIVEL` | Contundido, suspenso ou nulo: erro só com `bloquear_indisponivel`; senão vai em `avisos` | posição e atleta |
  | `RESERVAS_DESATIVADAS` | Reservas enviadas com `config_jogo.reservas` desligado | — |
  | `RESERVA_TECNICO` | Técnico não tem reserva | `TEC` e atleta |
  | `RESERVA_POSICAO_REPETIDA` | Mais de um reserva na posição | posição e atleta |
  | `RESERVA_SEM_TITULAR` | Reserva de posição que o esquema não tem | posição e atleta |
  | `RESERVA_CARO` | Reserva mais caro que o titular mais barato da posição | posição e atleta |
  | `RESERVA_LUXO_DESATIVADA` | Reserva de luxo enviado com `config_jogo.reserva_luxo` (ou as reservas) desligado | posição e atleta |
  | `RESERVA_LUXO_FORA_DO_BANCO` | O reserva de luxo não está entre os `reservas` | posição e atleta |

  Outros: `TIME_INEXISTENTE` (404, o usuário ainda não criou o time), `NOME_EM_USO` (409) e
  `ESCALACAO_OCULTA` (403). Corpo malformado (sem `esquema` ou `atletas`) é 400.
- **Resposta da escalação** (`GET` e `PUT`): `temporada`, `rodada`, `statusRodada`, `mercadoAberto`, `time`,
  `esquema`, `capitaoId`, `copiada`, `patrimonio` (antes da rodada), `custo`, `saldo`, `pontos` (do time, depois
  da consolidação), `atletas` (posição, clube, status, `precoCompra`, `pontos` na rodada, `capitao`), `avisos`
  (atletas indisponíveis) e `reservas` (posição, clube, status, `preco`, `pontos`, `substituiu` e `luxo`). Sem escalação na rodada: `esquema` nulo e `atletas` vazio.
- **Escalação dos outros** (`GET /api/times/{id}/rodadas/{numero}`): a própria sempre; a de outro time só quando
  o mercado daquela rodada já fechou (403 `ESCALACAO_OCULTA` antes).
- **Ciclo da rodada** (`CicloTimesEscalacao`, chamado pelo ciclo da #18; os dois métodos são idempotentes):
  - `consolidar(rodada)`: depois dos pontos finais em `atleta_rodada.pontos`, grava `time_rodada` de **todos** os
    times. `pontos` = Σ dos escalados + bônus do capitão (`CalculadoraPontuacao.pontosTime`; atleta sem pontos
    vale 0), depois das reservas (`Substituicoes`, docs/REGRAS.md §1.1): o reserva entra no lugar do titular da
    posição que não entrou em campo (`pontuacao_atleta_rodada.jogou`) se jogou e fez mais pontos; o reserva de
    luxo também entra no lugar do pior titular da posição que jogou, se fez mais pontos (§1.2). Quem entra no lugar
    do capitão herda a braçadeira. As parciais (#25) aplicam a mesma regra ao vivo. `patrimonio` = patrimônio antes da rodada + Σ (preço na rodada seguinte − preço de compra); atleta
    sem preço na rodada seguinte não varia, então rode **depois** da valorização (#23), ou rode de novo depois
    dela. `valor_time` = Σ dos preços depois da valorização. Quem não escalou fica com 0 ponto e o patrimônio de
    antes. Rodar de novo (ex.: scouts corrigidos) regrava os valores sem acumular a valorização.
  - `abrirRodada(rodada)`: quem ainda não tem escalação na rodada recebe uma cópia da última escalação da
    temporada (`copiada = true`), com o preço de compra do mercado da nova rodada (sem preço nela, fica o
    anterior). Atletas que ficaram indisponíveis, sem clube ou sem preço **são mantidos** (pontuam 0, como em
    `docs/REGRAS.md` §1); a cópia não é validada e o usuário corrige ao salvar de novo. Quem já escalou mantém os
    atletas; só o preço de compra passa a ser o do mercado da rodada (muda se a escalação foi salva antes de os
    preços existirem ou se a valorização foi refeita), para a variação não contar duas vezes no patrimônio.
- **Relógio:** `config/RelogioConfig` expõe o `Clock` do sistema; os testes trocam por um relógio controlado
  (`RelogioDeTeste`).

## Ciclo da rodada (#18)

Pacote `rodada`. Automatiza `ABERTO → FECHADO → EM_APURACAO → CONSOLIDADA → próxima rodada ABERTO`
(`CicloRodadaService`), na temporada atual (ou `APP_CICLO_TEMPORADA`). Todo horário vem do `Clock` injetável
(`config.RelogioConfig`): os testes e o replay (#26) trocam o relógio.

**Máquina de estados** (`MaquinaEstadosRodada`): `ABERTO→FECHADO`, `FECHADO→EM_APURACAO`, `FECHADO→ABERTO` (reabrir,
só o ADMIN) e `EM_APURACAO→CONSOLIDADA`. Qualquer outra transição, ou uma transição numa rodada que não é a atual
(a primeira não consolidada), responde **409**. A mudança de status no banco só acontece se o status ainda é o
esperado (`UPDATE ... WHERE status = :de`).

**Passos automáticos:**

1. **Fechamento** (job `ciclo-fechamento`, a cada 1 min): no `rodada.fechamento_mercado`, se gravado, ou
   `minutos_fechamento_mercado` antes do 1º jogo válido (adiados e cancelados não contam). O horário efetivo fica
   gravado na rodada.
2. **Início da apuração**: no início do 1º jogo válido (`FECHADO → EM_APURACAO`).
3. **Apuração** (job `ciclo-apuracao`, a cada 15 min): se alguma partida da janela já devia ter terminado
   (`app.ciclo.conferir-status-apos`, 4 h após o início) e ainda está agendada ou em andamento, busca o status da
   rodada inteira (`/fixtures?league&season&round=Regular Season - N`, **1 requisição**, cache de 1 h, prioridade
   `CONSOLIDACAO`). Depois ingere os scouts das encerradas que ainda não estão prontos
   (`IngestaoScoutsService.ingerirPartida`, que respeita as 2 buscas por partida) e recalcula as parciais.
4. **Consolidação**, quando toda partida **da janela** está encerrada e com scouts (convertidos, sem GC pendente,
   com atletas ou busca definitiva; com `APP_CICLO_AGUARDAR_CONFIRMACAO=true`, só após a busca definitiva):
   pontos finais, `atleta_rodada.pontos` (0 para quem não pontuou), suspensões, `CicloTimes.consolidar` e o
   status. Se a rodada não consolidar até 12 h depois do início do último jogo válido, sai **um** alerta com as
   pendências (corrija os scouts ou force a consolidação).
5. **Abertura da seguinte**: linhas de `atleta_rodada` da rodada N+1, `ValorizacaoPrecos.valorizar`, status de
   suspensão, `CicloTimes.abrirRodada`, `ciclo_rodada.aberta_em` e os contundidos (`/injuries`; se falhar, não trava
   o ciclo). A rodada 1 não passa por aqui: os preços dela vêm de `POST /api/admin/mercado/precos-iniciais`.

**Janela da rodada e jogo adiado:** a janela vai do fechamento do mercado até o 1º jogo válido da rodada seguinte
(sem ela, 7 dias depois do fechamento). Fica fora da janela a partida adiada (`PST`), cancelada, remarcada para
depois do fim ou antecipada para antes do fechamento (para tratar um jogo antecipado, grave o
`fechamento_mercado` da rodada). Partida fora da janela **nunca trava a consolidação**. Com
`partida_fora_janela = INVALIDA` seus atletas pontuam 0 e não contam jogo; com `VALIDA` ela conta se já tiver
scouts na consolidação.

**Parciais e pontos (para #25):** tabela `pontuacao_atleta_rodada` (rodada × atleta): `partida_id`, `clube_id`,
`pontos`, `jogou`, `fora_da_janela`, `parcial` e `atualizado_em`. Recalculada **inteira** a cada apuração a partir
dos scouts gravados (API e correções do ADMIN); `parcial = TRUE` durante a rodada e `FALSE` depois da
consolidação. Só entram partidas já encerradas e ingeridas (não há scouts ao vivo). Técnicos (posição TEC do clube
no catálogo) recebem Σ jogadores ÷ 11 + V. Atleta com duas partidas na rodada: vale a primeira.
`ciclo_rodada.ultima_apuracao_em` diz quando as parciais foram atualizadas.

**Média e jogos** (linhas da rodada N+1): como no Cartola, média = soma dos pontos ÷ jogos, contando só as rodadas
da temporada em que o atleta **entrou em campo** numa partida que vale (técnico: o clube jogou). Cartão no banco
pontua, mas não conta jogo. Quem já tinha preço repete o preço (variação 0) até a valorização (#23); atletas com
clube e sem preço (ex.: criados pela ingestão) entram com a faixa da posição.

**Valorização** (#23, `ValorizacaoPrecosCalculada` e `FormulaValorizacao`): na abertura da rodada N+1, recalcula
`preco` e `variacao` (preço novo − preço antigo, exata) de quem **jogou** a rodada N (técnico inclusive); quem não
jogou repete o preço. Fórmula e parâmetros em `docs/REGRAS.md` §5; a calibração, em `docs/VALORIZACAO.md`. Os
parâmetros ficam em `config_jogo` (colunas `valorizacao_*`), saem em `config.valorizacao` de `GET /api/regras` e
mudam no `valorizacao` (opcional, e cada campo dele também) de `PUT /api/admin/regras/config`; valem a partir da
próxima valorização. Idempotente: refaz todas as linhas da N+1 a partir de `atleta_rodada.preco` e
`pontuacao_atleta_rodada` da N. Para **reprocessar** a rodada N com scouts corrigidos e a N+1 aberta: regrave
`pontuacao_atleta_rodada` e `atleta_rodada.pontos` da N, chame `valorizar(N, N+1)` e depois
`CicloTimes.abrirRodada(N+1)`, que refaz o patrimônio. Os preços só são refeitos na N+1: não reprocesse uma rodada
anterior à última consolidada sem refazer, em ordem, todas as seguintes.

**Suspensão por cartões** (decisão de 10/12/2026, `SuspensaoService`): na consolidação, CV numa partida da rodada
suspende para a seguinte. Os amarelos somados desde a rodada de origem da última suspensão por amarelos, ao atingir
`config_jogo.amarelos_para_suspensao` (padrão 3), também suspendem, e a contagem volta a zero. Os amarelos do jogo
da expulsão não contam. A suspensão fica em `suspensao_atleta` (atleta, rodada a cumprir, rodada de origem, motivo
`CV` ou `AMARELOS`). O status vira `SUSPENSO` (origem `AUTOMATICO`) na abertura da rodada em que ele cumpre e volta
a `PROVAVEL` na abertura da seguinte; status `MANUAL` dado na rodada em curso não muda. Suspenso prevalece sobre contundido automático.

**Ganchos para outros módulos** (beans opcionais; zero, um ou mais):

| Interface | Quando | O que já está gravado |
|---|---|---|
| `CicloTimes.consolidar(rodada)` (#19) | Na consolidação, numa transação que termina com a rodada `CONSOLIDADA` | `pontuacao_atleta_rodada` final e `atleta_rodada.pontos` da rodada (nunca nulos), suspensões |
| `ValorizacaoPrecos.valorizar(consolidada, proxima)` (#23) | Na abertura da `proxima` | `atleta_rodada.pontos` da consolidada; linhas da `proxima` com o preço anterior, variação 0, média e jogos |
| `CicloTimes.abrirRodada(rodada)` (#19) | Na abertura, depois da valorização | Preços finais da rodada em `atleta_rodada`, status de suspensão |

Os ganchos rodam na transação do ciclo (use a propagação padrão) e **precisam ser idempotentes**: se algo falha,
a transação é desfeita e o passo é repetido na próxima execução.

**Execução única e retomada:** toda execução (jobs e ADMIN) segura a trava `ciclo-rodada` do ShedLock (tabela
`shedlock`, horário do banco, presa no máximo 30 min se a instância morrer). Os passos gravam em transações curtas
e idempotentes (pontos substituídos inteiros, `ON CONFLICT` em preços e suspensões); se o job cair no meio, a
execução seguinte refaz o passo sem duplicar pontos. Abertura interrompida (anterior consolidada e
`ciclo_rodada.aberta_em` nulo) é retomada.

**Cota da API-Football:** por rodada, ~1 requisição de status por horário de jogo (só quando alguma partida já
devia ter terminado, no máximo 1 por hora), as ~10 a 13 de scouts da #16 e 1 de `/injuries` na abertura: cerca de
20 a 30 requisições por rodada, com prioridade `CONSOLIDACAO` (pode usar a reserva da cota).

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/rodadas/ciclo?temporada=` | logado | Ciclo da rodada atual (status, fechamento, `mercadoAberto`, horários, partidas encerradas e prontas) |
| `GET /api/admin/rodadas/ciclo?temporada=` | ADMIN | O mesmo, com cada partida (`situacao`: `PRONTA`, `FORA_DA_JANELA`, `NAO_ENCERRADA`, `AGUARDANDO_SCOUTS`), as pendências e as transições permitidas |
| `GET /api/admin/rodadas/{numero}/ciclo?temporada=` | ADMIN | O mesmo, para uma rodada |
| `POST /api/admin/rodadas/ciclo/avancar?apurar=true` | ADMIN | Roda o ciclo agora, como o job; 409 se ele já está rodando |
| `POST /api/admin/rodadas/{numero}/status?temporada=` | ADMIN | Força uma transição: `{"status": "FECHADO"}`; para reabrir, `{"status": "ABERTO", "fechamentoMercado": "2027-01-27T21:29:00Z"}` (no futuro; omitido, o calculado). `CONSOLIDADA` apura, consolida mesmo com pendências e abre a seguinte. 409 se inválida |
| `POST /api/admin/rodadas/{numero}/apuracao?temporada=` | ADMIN | Apura agora (status, scouts, parciais), sem consolidar; use depois de corrigir scouts. Só em `EM_APURACAO` |
| `POST /api/admin/rodadas/{numero}/reprocessamento?temporada=` | ADMIN | Reprocessa a rodada (ver "Painel do ADMIN") |

## Painel do ADMIN (#22)

Plano B da API: uma rodada inteira pode ser apurada só com lançamento manual. Migration `V14__painel_admin.sql`.

**Partida manual** (`rodada.PartidaAdminService`):

- **Resultado** (status, placar, data): `partida.resultado_manual` faz a sincronização e o ciclo ignorarem a
  partida até o ADMIN devolvê-la ao automático (os valores mudam na sincronização seguinte).
- **Pronta** (`partida.scouts_manuais`): a partida com ID na API-Football, que esperaria a conversão da API, passa a
  valer só com os scouts lançados, sem nenhuma requisição. Exige ao menos uma participação gravada.
- Com a rodada consolidada, as escritas só são aceitas enquanto ela pode ser reprocessada; senão, 409.

**Reprocessamento** (sob a trava do ciclo; idempotente): em `EM_APURACAO`, reconverte o cache e apura de novo. Em
`CONSOLIDADA`, só a última, com a seguinte `ABERTO` e antes do fechamento (ou sem seguinte). Numa transação só:
pontos, `atleta_rodada.pontos`, suspensões, média/jogos e preços da seguinte (que antes voltam aos da consolidada,
e então rodam os `ValorizacaoPrecos`), `preco_compra` das escalações já salvas na seguinte e `CicloTimes.consolidar`.
Uma escalação já salva pode passar do patrimônio; a conferência é feita no próximo salvamento.

**Auditoria** (`admin.AuditoriaFilter`, tabela `auditoria_admin`): toda escrita em `/api/admin/**` de um usuário
logado fica registrada com usuário, horário, rota e resultado (`SUCESSO`, `FALHA` ou `NEGADO`), inclusive as de
endpoints novos. O filtro nunca lê corpo nem query string, então senhas, tokens e links não chegam ao log; um
endpoint acrescenta detalhes com `Auditoria.detalhar(...)` (nunca passe um segredo). Requisições anônimas (401) não
entram. Não há limpeza automática.

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/admin/partidas/{id}` | ADMIN | Partida com a grade de atletas e scouts |
| `PUT/DELETE /api/admin/partidas/{id}/resultado` | ADMIN | Define `{"status", "placarCasa", "placarVisitante", "dataHora"}` / devolve ao automático |
| `PUT /api/admin/partidas/{id}/scouts` | ADMIN | Lança vários atletas, tudo ou nada: `{"atletas": [{"atletaId", "entrouEmCampo", "minutos", "scouts"}]}` |
| `PUT/DELETE /api/admin/partidas/{id}/pronta` | ADMIN | Dá como pronta só com dados manuais / volta a usar a API |
| `POST /api/admin/partidas/{id}/reprocessamento` | ADMIN | Reprocessa a partida e a rodada dela |
| `GET /api/admin/auditoria?resultado=` | ADMIN | Log de auditoria (paginado, do mais novo) |

## Ligas (#24)

Pacote `liga`, tabelas `liga` (`tipo` e `config` em JSON) e `liga_membro` (migration V15). Só existe o tipo
`PONTOS_CORRIDOS`; o mata-mata (#29) entra como outro `tipo`, com a própria `config`.

- **Participante** é o usuário, não o time: quem ainda não criou o time, ou não escalou, aparece com 0.
- **Ranking:** sempre calculado de `time_rodada` (`CalculadoraRanking`), só com rodadas `CONSOLIDADA`; nada é
  persistido, então uma rodada reprocessada já aparece corrigida. Rodada não consolidada no parâmetro: 404.
  A variação (posições ganhas ou perdidas) compara com a rodada consolidada anterior.
- **Desempate:** configurável por liga (`config.desempate`); padrão `MAIOR_PONTUACAO` (numa rodada) e depois
  `PATRIMONIO` (docs/REGRAS.md §6). Persistindo o empate, nome do time e id, para a ordem ser estável.
- **Destaques:** com o mercado da rodada aberto a resposta vem vazia, para não revelar a escalação de ninguém.
- **Convite:** um link por liga, o mesmo para todos, sem validade até ser trocado ou revogado. O banco guarda só
  o hash, então o link aparece uma vez, ao ser gerado. Só entra quem está logado.
- Liga de que o usuário não participa (e ele não é ADMIN) responde 404.

## Parciais (#25)

Pacote `parciais`, sem tabela própria: lê `pontuacao_atleta_rodada`, os scouts e as escalações.

| Rodada atual | O que as parciais mostram |
|---|---|
| Mercado aberto | A última rodada consolidada (nada, na 1ª). Nunca a rodada aberta: as escalações são secretas |
| Mercado fechado (`FECHADO`, ou `ABERTO` depois do horário) | A rodada, com todos em 0 (`emAndamento = true`) |
| `EM_APURACAO` | Os pontos da última apuração; mudam a cada ciclo |
| Temporada encerrada | A última rodada, com os pontos de `time_rodada` |

- **Pontos do time:** o mesmo `CalculadoraPontuacao.pontosTime` da consolidação, e atleta sem linha em
  `atleta_rodada` vale 0, como nela. A última parcial é igual ao resultado final (`ParciaisApiTests`).
- **Situação** de cada atleta: `NAO_JOGOU_AINDA`, `JOGANDO`, `AGUARDANDO_SCOUTS`, `JOGOU`, `NAO_ENTROU`, `SEM_JOGO`,
  mais o aviso `foraDaJanela`.
- **Cache:** só os pontos dos atletas, iguais para todos, ficam em memória por `app.parciais.cache` (15 s).
  Escalações e dados do usuário são lidos a cada consulta.
- **Limitação:** os pontos de um jogo entram depois que ele termina e os scouts são apurados, não lance a lance.
  Ver "Parciais e jogos em andamento" em `docs/API-FOOTBALL.md`.

## Segurança e login (#9, #42)

- **Acesso restrito ao grupo:** não há auto-cadastro. O ADMIN cadastra cada participante (nome, usuário,
  e-mail opcional e papel) e recebe um **link de ativação** de uso único (7 dias), que manda pelo
  WhatsApp. Com o link, a pessoa define a própria senha (`/ativar?token=...` no front) e já entra.
  Esqueceu a senha: o ADMIN gera um novo link (os anteriores deixam de valer).
- **Login com usuário e senha** em `POST /api/auth/login` (aceita o usuário ou o e-mail). Senhas em
  BCrypt (mínimo de 8 caracteres). Usuário ou senha errados têm sempre a mesma resposta (401); após
  5 senhas erradas seguidas o login com senha fica bloqueado por 15 minutos. Durante o bloqueio, senha
  errada continua respondendo 401 (não revela que a conta existe) e só a senha certa recebe 429. Um
  ADMIN desfaz o bloqueio desativando e reativando a conta. Tokens dos links só ficam no banco como
  SHA-256; desativar a conta, trocar a senha ou usar um link invalida os outros links pendentes.
- **Admin inicial:** com `APP_ADMIN_USUARIO` e `APP_ADMIN_SENHA` definidos, a subida cria esse ADMIN se
  a liga ainda não tem nenhum ADMIN. Nunca altera um usuário existente: depois de trocar a senha pelo
  app, remova `APP_ADMIN_SENHA`.
- **Login com Google (opcional)** (OAuth2/OIDC, `spring-boot-starter-oauth2-client`), habilitado só com
  `GOOGLE_CLIENT_ID`. O fluxo começa em `/oauth2/authorization/google` e volta em
  `/login/oauth2/code/google`. Entra quem tem usuário **ativo** com aquele e-mail ou está em
  `APP_ADMIN_EMAILS` (entra como ADMIN). Sem cadastro volta para `/login?erro=nao-convidado`; conta
  desativada, para `/login?erro=desativado`. O nome é o que o ADMIN cadastrou; do Google vem só a foto.
- **Conta conferida a cada requisição:** o `SessaoUsuarioFilter` busca o usuário da sessão no banco e
  põe um `UsuarioLogado` (id e papel) como principal, o mesmo nos dois logins. A sessão do Google fica
  ligada ao id do usuário (não ao e-mail). Conta desativada perde a
  sessão na requisição seguinte, e uma mudança de papel vale na hora. Nos controllers, use
  `@AuthenticationPrincipal UsuarioLogado eu`.
- **Gestão:** não há exclusão (para preservar times e histórico), só desativação. O ADMIN não desativa
  nem rebaixa a si mesmo, e a liga nunca fica sem um ADMIN ativo.
- **Sessão** em cookie `JSESSIONID` HttpOnly, `SameSite=Lax` (`Secure` em prod), 7 dias. O front chama
  o backend **pela mesma origem**: o nginx do front (prod) e o Vite (dev) fazem proxy de `/api`,
  `/actuator`, `/oauth2`, `/login/oauth2` e `/logout`. Por isso o backend usa
  `server.forward-headers-strategy=framework`: o `redirect_uri` do Google e os links de ativação saem
  com o domínio do front. O login com senha troca o id da sessão e renova o token CSRF.
  As sessões ficam em memória: um redeploy desloga todo mundo (basta entrar de novo).
- **CSRF** ligado: o token vai no cookie `XSRF-TOKEN` e volta no cabeçalho `X-XSRF-TOKEN` (o
  `apiFetch` do front faz isso).
- **Rotas:** `/actuator/health`, Swagger, `/v3/api-docs` e `/api/auth/**` são públicos; `/api/admin/**`
  exige ADMIN; o resto exige login. Sem sessão a API responde **401** (nunca redireciona).

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/auth/opcoes` | público | Formas de login: `{"google": true/false}` |
| `POST /api/auth/login` | público | `{"usuario", "senha"}` → usuário logado; 401 inválidos, 429 bloqueado |
| `GET /api/auth/ativacao?token=` | público | Dono do link (`nome`, `login`, `email`, `temSenha`); 404 se não vale mais |
| `POST /api/auth/ativar` | público | `{"token", "senha"}`: define a senha e entra; 404 se o link não vale mais |
| `GET /api/me` | logado | Usuário logado (`id`, `nome`, `login`, `email`, `foto`, `papel`, `temSenha`) |
| `POST /api/me/senha` | logado | `{"senhaAtual", "novaSenha"}` (a atual só para quem já tem senha) |
| `GET /api/admin/usuarios` | ADMIN | Participantes com papel, situação e último acesso |
| `POST /api/admin/usuarios` | ADMIN | Cadastra `{"nome", "login", "email", "papel"}` e devolve o link (409 se já existe) |
| `PUT /api/admin/usuarios/{id}` | ADMIN | Edita nome, usuário, e-mail e papel |
| `POST /api/admin/usuarios/{id}/desativar` | ADMIN | Desativa (a sessão cai na hora) |
| `POST /api/admin/usuarios/{id}/reativar` | ADMIN | Reativa e desfaz o bloqueio por tentativas |
| `POST /api/admin/usuarios/{id}/link` | ADMIN | Novo link de ativação ou troca de senha |
| `POST /logout` | logado | Invalida a sessão (204) |

## Sincronização com a API-Football (#13)

O catálogo da temporada `API_FOOTBALL_TEMPORADA` (liga 71) é sincronizado pelo pacote `ingestao`:

- **`ProvedorDados`** é a interface independente do fornecedor (clubes, elenco, partidas); **`ApiFootballProvider`**
  a implementa com `/teams?league=71&season=S`, `/players/squads?team=T` (1 por clube) e a tabela inteira em
  **uma** chamada (`/fixtures?league=71&season=S`, `round = "Regular Season - N"` → rodada N).
- **`SincronizacaoService.sincronizar()`** é o ponto de entrada único: roda todo dia pelo `SincronizacaoJob`
  (`@Scheduled`, cron `app.api-football.sincronizacao.cron`) e sob demanda pelo ADMIN. Devolve um `Resumo`
  (`CONCLUIDA`, `ADIADA`, `FALHOU` ou `IGNORADA` se já havia uma rodando) e nunca lança exceção.
- **Idempotente** via `mapeamento_externo` (provedor `API_FOOTBALL`): rodar de novo não duplica nada. Partida
  remarcada atualiza data, rodada, status e placar; atleta transferido muda de clube no mesmo registro (o
  histórico continua ligado ao id); quem sai do elenco e não aparece em outro clube fica sem clube. A temporada
  é criada se não existir (sem virar a atual).
- **Posição provisória** dos atletas novos: a API só distingue goleiro/defensor/meia/atacante, então vira
  GOL/ZAG/MEI/ATA. LAT x ZAG é corrigido pela importação do Cartola (#15) ou pelo ADMIN; a sincronização não
  sobrescreve nome nem posição de quem já existe.
- **Cache bruto** (`api_resposta`): toda resposta 2xx sem `errors` é gravada sem alteração; erros nunca. Enquanto
  válida, a resposta é usada sem requisição (`app.api-football.validade.*`): clubes 1× por temporada, tabela
  1× por dia (20 h), elencos 1× por semana (diário nas janelas de transferência). Sem `API_FOOTBALL_KEY`, usa o
  cache mesmo vencido (dev local com o dump).
- **`QuotaGuard`**: contador diário persistido em `api_cota` (dia UTC, ajustado pelo header
  `x-ratelimit-requests-remaining`), reserva para jobs críticos e intervalo mínimo entre chamadas. Expõe
  `consumoHoje()`, `limiteDiario()`, `reserva()`, `restantesHoje()` e `podeChamar(Prioridade)`. Ao atingir a
  reserva a sincronização **adia** (`ADIADA`) sem falhar; a próxima execução continua de onde parou, porque o
  que já veio está no cache. HTTP 429: espera 60 s, 120 s... e, persistindo, adia.
- Na primeira execução são ~22 requisições (1 clubes + 1 tabela + 20 elencos), ~2,5 min com o intervalo de 7 s.
- **Testes** não usam rede: `ApiFootballFalso` troca o transporte HTTP pelas fixtures de
  `src/test/resources/api-football/` (tabela e clubes reais do spike, elencos escritos à mão).

| Endpoint | Acesso | Descrição |
|---|---|---|
| `POST /api/admin/sincronizacao` | ADMIN | Inicia a sincronização em segundo plano (202); 409 se já há uma rodando |
| `GET /api/admin/sincronizacao` | ADMIN | `emAndamento`, resultado da última execução (`ultima`) e cota do dia (`cota`) |

## Scouts por partida (#16)

Pacote `ingestao.scouts`. Busca `fixtures/players` (e `fixtures/events` só quando há gol contra), converte nos
scouts do Cartola e grava em três tabelas (migration `V9__scouts.sql`):

- **`participacao_partida`** (atleta × partida): `clube_id`, `minutos`, `entrou_em_campo` (`minutes > 0`),
  `origem`. Separada dos scouts para não repetir os minutos em cada código e para registrar quem entrou sem
  nenhum scout (e o reserva que levou cartão no banco).
- **`scout_atleta_partida`** (atleta × partida × código): `quantidade`, `origem` (`API` ou `MANUAL`).
- **`ingestao_partida`**: buscas feitas, se já é definitiva, última conversão e GC pendente.

Regras:

- **Conversão** (`ConversorScouts`, puro, testado contra o `para_scouts` do spike): tabela de
  [docs/API-FOOTBALL.md](../docs/API-FOOTBALL.md). FT não existe na API e vira FD/FF. GC vem dos eventos
  (`type=Goal`, `detail=Own Goal`), atribuído pelo id do jogador. SG é calculado com a posição **do catálogo**
  (GOL/LAT/ZAG), entrou em campo, minutos ≥ `config_jogo.minutos_minimos_sg` (da temporada da partida, senão da
  atual) e placar sem gol sofrido. V do técnico fica para a pontuação da rodada (#18): técnicos não vêm na API.
- **No máximo 2 buscas por partida encerrada:** a primeira a partir de 4 h do início (~2 h após o fim) e a
  confirmação depois de 24 h do início; uma busca feita após 24 h já é definitiva (backfill de jogos antigos:
  1 busca). Depois, só o cache. `fixtures/events` só quando o placar do time é maior que a soma de
  `goals.total` dos jogadores dele.
- **Idempotente:** cada ingestão substitui as linhas `API` da partida; linhas `MANUAL` (scouts e participação)
  nunca são sobrescritas nem apagadas. Reprocessar não duplica.
- **Reprocessar** lê só o cache bruto (`api_resposta`): zero requisições.
- **Atletas fora do catálogo** que aparecem na partida são criados (posição provisória da API, clube da
  partida) e mapeados em `mapeamento_externo`, como na sincronização. Os existentes não mudam.
- **Cota:** ingestão sob demanda usa a prioridade `SINCRONIZACAO`, o backfill usa `BACKFILL`. Na reserva, adia
  (`ADIADA`) sem falhar. Se a cota acabar entre jogadores e eventos, grava sem o GC (`PARCIAL`) e a próxima
  ingestão busca só os eventos.
- **Backfill** (`backfill-scouts`, desligado por padrão): partidas encerradas da temporada
  `API_FOOTBALL_TEMPORADA` ainda não ingeridas (ou com confirmação ou GC pendente), da mais antiga para a mais
  nova, até `API_FOOTBALL_BACKFILL_ORCAMENTO` requisições no dia. Roda no `MonitorJobs`, com agenda de 26h
  quando ligado.
- **Para a pontuação (#18):** `ScoutsRepositorio.daPartida(partidaId)` devolve `ScoutsNaPartida` por atleta
  (clube, posição, minutos, scouts e códigos manuais); `paraCalculo()` dá o `ScoutsAtleta` da
  `CalculadoraPontuacao`.

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/admin/scouts` | ADMIN | Ingestão em andamento, último lote (rodada, reprocessamento ou backfill) e cota do dia |
| `POST /api/admin/scouts/partidas/{partidaId}/ingestao` | ADMIN | Ingere uma partida (respeita as 2 buscas); 409 se outra ingestão está rodando |
| `POST /api/admin/scouts/rodadas/{rodada}/ingestao?temporada=` | ADMIN | Ingere a rodada em segundo plano (202); 409 se outra ingestão está rodando |
| `POST /api/admin/scouts/rodadas/{rodada}/reprocessamento?temporada=` | ADMIN | Reconverte a rodada a partir do cache, sem requisições |
| `GET /api/admin/scouts/partidas/{partidaId}` | ADMIN | Scouts gravados da partida, por atleta |
| `PUT /api/admin/scouts/partidas/{partidaId}/atletas/{atletaId}` | ADMIN | Correção manual: `{"scouts": {"G": 1, "CA": 0}, "entrouEmCampo": true, "minutos": 90}` (todos opcionais; 0 zera o valor da API) |

`temporada` omitida vale `API_FOOTBALL_TEMPORADA`.

## Observabilidade (#12)

Runbook completo em [docs/OPERACAO.md](../docs/OPERACAO.md).

- **Logs:** em `prod`, JSON no formato ECS (nativo do Spring Boot), um evento por linha. Os campos do MDC
  (`job`, `execucao`, `rodada`, `duracao_ms`) saem no topo do JSON.
- **Jobs:** rode todo job agendado com `MonitorJobs.executar(job, tarefa)` (ou `executar(job, rodada,
  tarefa)` / `executarComResultado(job, rodada, supplier)`). Cada execução fica em `execucao_job`; uma falha
  é registrada, alertada na hora e relançada. `MonitorJobs.registrarAgenda(job, intervaloMaximo)` (ou
  `app.observabilidade.jobs.<job>`) faz sair um alerta se o job passar desse intervalo sem iniciar.
- **Alertas:** `Alertas.enviar(mensagem)` manda para o Discord e/ou Telegram e sempre loga em `ERROR`; sem
  canal configurado o app sobe normalmente. Exceções não tratadas na API (500) também geram alerta, no
  máximo um por tipo por hora.
- **Cota da API-Football:** o `QuotaGuard` (#13) implementa `ConsumoCota` (`consumoHoje()`, `limiteDiario()`).
  A cada verificação (padrão 5 min, `app.observabilidade.intervalo-verificacoes`), ao atingir 80% do limite, sai um alerta por dia (UTC). Sem implementação, nada acontece.
- A sincronização diária (`sync-api-football`) já roda no `MonitorJobs`, com agenda de 26h; o backfill de
  scouts (`backfill-scouts`) também, quando ligado. Os jobs do ciclo da rodada (`ciclo-fechamento` e
  `ciclo-apuracao`, este com agenda de 1h) também.
- `@EnableScheduling` fica em `config.AgendamentoConfig`; o perfil `test` desliga as verificações agendadas.

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/admin/observabilidade` | ADMIN | Jobs (intervalo máximo, última execução, atrasado), 20 últimas execuções, falhas e alertas recentes, cota do dia e canais de alerta |

## Erros

Os erros seguem o padrão **Problem Details** (RFC 9457, `application/problem+json`).
`shared/GlobalExceptionHandler` converte exceções não tratadas em 500 genérico, sem stack trace.

## Organização dos módulos

Pacote base `com.fantasygoalfather`, um pacote por módulo (ver `docs/PLANO.md` §3):

| Pacote      | Responsabilidade                                                        |
|-------------|-------------------------------------------------------------------------|
| `catalogo`  | Clubes, atletas, partidas, rodadas e temporadas                         |
| `ingestao`  | `ProvedorDados` e implementações (API-Football, manual)                 |
| `regras`    | Pesos dos scouts e parâmetros do jogo por temporada (editáveis pelo ADMIN) |
| `pontuacao` | Motor de regras: scouts → pontos                                        |
| `mercado`   | Estado da rodada, preços, valorização e status dos atletas              |
| `rodada`    | Ciclo da rodada: fechamento, apuração (parciais), consolidação, suspensão e jobs |
| `escalacao` | Formação, orçamento e capitão; trava no fechamento do mercado           |
| `liga`      | Pontos corridos, mata-mata e rankings                                   |
| `conta`     | Autenticação e perfil                                                   |
| `admin`     | Auditoria das ações administrativas                                     |
| `config`    | Configurações transversais (segurança, OpenAPI, relógio, ShedLock)      |
| `observabilidade` | Execução monitorada de jobs, alertas, verificação de agenda e de cota |
| `shared`    | Código compartilhado (tratamento de erros etc.)                         |
