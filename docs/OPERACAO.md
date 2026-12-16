# Operação: logs, alertas, backup e uptime

Runbook de produção (Railway) da issue #12. O que é código já vem no deploy; o que é configuração manual
está marcado com **Passo manual**.

## 1. Logs estruturados

No perfil `prod` o backend escreve um JSON por linha no formato [ECS](https://www.elastic.co/guide/en/ecs/current/index.html)
(`logging.structured.format.console: ecs` em `application-prod.yml`, nativo do Spring Boot). Os perfis
`local` e `test` continuam com o log em texto.

Campos úteis:

| Campo | Conteúdo |
|---|---|
| `log.level`, `log.logger`, `message` | Nível, classe e mensagem |
| `error.type`, `error.message`, `error.stack_trace` | Exceção, quando houver |
| `job` | Nome do job (ex.: `sync-api-football`), em todo log emitido durante o job |
| `execucao` | Id da execução na tabela `execucao_job`: correlaciona todos os logs de uma execução |
| `rodada` | Rodada, quando o job é de uma rodada |
| `duracao_ms` | Duração, no log de fim (ou de falha) do job |

No Railway (aba **Logs** do serviço `backend`), filtre por atributo, por exemplo `@job:sync-api-football`,
`@execucao:42` ou `@log.level:ERROR`.

## 2. Jobs monitorados

Todo job agendado roda dentro do `MonitorJobs` (pacote `observabilidade`). Exemplo real, a sincronização
diária com a API-Football (`ingestao.SincronizacaoJob`):

```java
@Scheduled(cron = "${app.api-football.sincronizacao.cron}", zone = "America/Sao_Paulo")
void executar() {
    monitor.executarComResultado("sync-api-football", null, this::sincronizarOuFalhar);
}
// No construtor, só com o agendamento ligado (cron diferente de "-"):
monitor.registrarAgenda("sync-api-football", Duration.ofHours(26));   // alerta se passar 26h sem rodar
```

- A sincronização devolve um resumo em vez de lançar exceção: `FALHOU` vira falha do job (registro +
  alerta), `ADIADA` (cota na reserva) não é falha, mas manda **um** alerta por dia.
- A execução sob demanda (`POST /api/admin/sincronizacao`) não passa pelo monitor: quem dispara acompanha
  em `GET /api/admin/sincronizacao`.
- O backfill de scouts (`backfill-scouts`, #16) segue o mesmo padrão, com agenda de 26h só quando
  `API_FOOTBALL_BACKFILL_CRON` está ligado. Parar no orçamento do dia ou na reserva da cota (`ADIADA`) é o
  esperado e não gera alerta; `FALHOU` vira falha do job.
- O ciclo da rodada (#18) tem dois jobs, descritos na seção "Jobs do ciclo da rodada" abaixo.
- Cada execução vira uma linha em `execucao_job` (`EXECUTANDO` → `SUCESSO` ou `FALHA`, com início, fim,
  duração e erro), gravada em transação própria.
- **Falha:** o erro é registrado, o alerta sai **na hora** (envio síncrono, timeout de 5 s) e a exceção é
  relançada.
- **Não rodou no horário:** a cada 5 min (configurável, ver seção 4) o backend confere os jobs com agenda registrada (no código, como
  acima, ou em `app.observabilidade.jobs.<job>: 26h`). Se o último início é mais antigo que o intervalo
  máximo, sai um alerta, uma vez por atraso. Um job que nunca rodou conta a partir da subida do app.
- **Erro 500 na API:** exceção não tratada gera alerta, no máximo um por tipo de exceção por hora.

Painel do ADMIN: `GET /api/admin/observabilidade` devolve cada job (intervalo máximo, última execução,
se está atrasado), as 20 últimas execuções, o consumo da cota da API-Football e quais canais de alerta
estão configurados.

### Jobs do ciclo da rodada (#18)

Detalhes do ciclo em [backend/README.md](../backend/README.md), seção "Ciclo da rodada". Os dois jobs rodam sob a
trava `ciclo-rodada` do ShedLock (tabela `shedlock`): com mais de uma réplica do backend, só uma executa por vez.

| Job | Intervalo (variável) | O que faz |
|---|---|---|
| `ciclo-fechamento` | 1 min (`APP_CICLO_INTERVALO_FECHAMENTO`) | Fecha o mercado no horário e inicia a apuração no 1º jogo. Só consulta o banco; vira execução registrada só quando há uma transição vencida |
| `ciclo-apuracao` | 15 min (`APP_CICLO_INTERVALO_APURACAO`) | Status das partidas atrasadas, scouts, parciais, consolidação e abertura da rodada seguinte. Roda sempre (fora das rodadas, não faz nada); agenda de 1 h no monitor |

- `APP_CICLO_JOBS=false` desliga os dois (o ADMIN ainda pode rodar o ciclo pelos endpoints).
- O mercado fecha com no máximo 1 min de atraso. O status `aberto` de `GET /api/mercado/status` já é calculado
  pelo horário, então a escalação não fica aberta depois do fechamento mesmo que o job atrase.
- **Serverless:** os jobs só rodam com o backend acordado (seção 9). Em dia de rodada, mantenha o backend
  acordado (verificações a cada 5 min ou um monitor de uptime).
- **Falha no meio:** a execução seguinte retoma o passo sem duplicar pontos. Uma falha (ex.: um gancho de times
  lançando exceção) gera o alerta `Falha no job ciclo-apuracao`; a rodada continua `EM_APURACAO` até o problema
  ser resolvido.
- **Rodada que não consolida:** 12 h depois do início do último jogo válido sai **um** alerta (`Rodada N ... ainda
  não consolidou`) com as partidas pendentes. Confira em `GET /api/admin/rodadas/ciclo` (campo `pendencias` e a
  `situacao` de cada partida) e:
  - `AGUARDANDO_SCOUTS` sem estatísticas na API: lance os scouts com
    `PUT /api/admin/scouts/partidas/{id}/atletas/{atletaId}` e rode `POST /api/admin/rodadas/{n}/apuracao`;
  - `NAO_ENCERRADA` (jogo suspenso, status preso): force com `POST /api/admin/rodadas/{n}/status` e
    `{"status": "CONSOLIDADA"}` (consolida com o que houver e abre a rodada seguinte).
- **API-Football fora do ar (plano B, #22):** em *Administração → Rodada e scouts*, abra cada partida, lance os
  scouts dos dois times, salve o resultado (encerrada com placar, ou adiada) e toque em "Dar como pronta". Com todas
  prontas, o job consolida sozinho. Quando a API voltar, "Devolver ao automático" libera a partida.
- **Scout errado depois de consolidar:** corrija na partida e toque em "Reprocessar partida", enquanto o mercado da
  rodada seguinte está aberto.
- **Mercado fechado por engano:** `POST /api/admin/rodadas/{n}/status` com
  `{"status": "ABERTO", "fechamentoMercado": "<horário futuro, ISO-8601>"}`.
- **Cota:** cerca de 20 a 30 requisições por rodada (status 1× por horário de jogo, scouts e `/injuries`), com
  prioridade de consolidação (pode usar a reserva de `API_FOOTBALL_RESERVA`).

## 3. Alertas

Canais (todos opcionais; sem nenhum, o app sobe e os alertas só vão para o log em nível `ERROR`, com a
mensagem `ALERTA: ...`):

| Variável (serviço `backend`) | Uso |
|---|---|
| `APP_ALERTAS_WEBHOOK_URL` | Webhook do Discord |
| `APP_ALERTAS_TELEGRAM_TOKEN`, `APP_ALERTAS_TELEGRAM_CHAT_ID` | Bot do Telegram |
| `APP_ALERTAS_PREFIXO` | Texto no início do alerta, para saber o ambiente (padrão `goalfather`) |
| `APP_ALERTAS_COTA_PERCENTUAL` | Percentual da cota da API-Football que dispara o alerta (padrão `80`) |
| `APP_OBSERVABILIDADE_VERIFICACOES` | `false` desliga as verificações periódicas, qualquer que seja o intervalo (padrão `true`) |
| `APP_OBSERVABILIDADE_INTERVALO` | Intervalo entre as verificações (padrão `5m`). Ver seção 4 |
| `APP_OBSERVABILIDADE_ATRASO_INICIAL` | Espera entre a subida e a primeira verificação (padrão `1m`; `0s` é permitido) |

**Passo manual (Discord):** no servidor do grupo, crie um canal (ex.: `#goalfather-alertas`) →
*Editar canal* → *Integrações* → *Webhooks* → *Novo webhook* → *Copiar URL do webhook*. Cole em
`APP_ALERTAS_WEBHOOK_URL` no serviço `backend` do Railway e em `APP_ALERTAS_WEBHOOK_URL` do serviço de
backup (seção 5).

**Passo manual (Telegram, opcional):** fale com o `@BotFather` → `/newbot` → guarde o token. Adicione o
bot ao grupo, mande uma mensagem e abra `https://api.telegram.org/bot<TOKEN>/getUpdates` para ver o
`chat.id` (grupos têm id negativo). Preencha `APP_ALERTAS_TELEGRAM_TOKEN` e `APP_ALERTAS_TELEGRAM_CHAT_ID`.

**Teste do alerta (critério de aceite: menos de 5 min):** com o canal configurado em staging, force uma
exceção num job (por exemplo, uma `API_FOOTBALL_KEY` inválida e o job de sincronização disparado). O alerta
`[<prefixo>] Falha no job ...` chega no mesmo instante da falha; a linha aparece em
`GET /api/admin/observabilidade` com `status: FALHA`.

## 4. Cota da API-Football

O `ingestao.QuotaGuard` (#13) implementa `observabilidade.ConsumoCota` (`consumoHoje()`, `limiteDiario()`),
com o contador diário da tabela `api_cota`. Sem implementação no contexto, a verificação da cota não faz nada.

- O consumo do dia aparece em `GET /api/admin/observabilidade` (`cota.consumoHoje`, `limiteDiario`,
  `percentual`).
- A cada 5 min o backend confere: ao atingir 80% sai **um** alerta por dia (o dia da cota vira à
  meia-noite UTC). O controle fica na tabela `alerta_enviado`, então não se repete após um redeploy.

### Intervalo das verificações

As verificações de cota e de jobs atrasados (seção 2) rodam juntas, por padrão a cada 5 min, começando 1 min
após a subida. Para mudar sem novo build, defina no serviço `backend`:

- `APP_OBSERVABILIDADE_INTERVALO` (`app.observabilidade.intervalo-verificacoes`, padrão `5m`): tempo entre o fim
  de uma verificação e o início da próxima. Aceita `30s`, `15m`, `2h` ou ISO-8601 (`PT15M`).
- `APP_OBSERVABILIDADE_ATRASO_INICIAL` (`app.observabilidade.atraso-inicial-verificacoes`, padrão `1m`): espera
  até a primeira verificação.

Intervalo zero ou negativo (ou atraso inicial negativo) impede a subida, com a mensagem indicando a variável.
Com `APP_OBSERVABILIDADE_VERIFICACOES=false` nada é verificado, qualquer que seja o intervalo.

Orientação de valores (Serverless ligado em todos os serviços, ver #48):

| Fase | Intervalo | Por quê |
|---|---|---|
| Antes do lançamento, sem uso real | até `2h` | Aceitável se o atraso do alerta de cota for tolerável |
| Uso normal | `30m` no máximo | Limite recomendado para produção |
| Mercado aberto e rodadas | `5m` (padrão) | Alerta de cota a tempo de agir |

Efeito do valor escolhido:

- **Alerta de cota:** pode chegar até um intervalo depois de a cota passar de 80%. No plano grátis, uma
  sincronização ou um backfill pode gastar o resto da cota nesse tempo.
- **Alerta de job atrasado:** perde pouco, porque a sincronização diária só é considerada atrasada após 26 h.
- **Serverless do Railway:** cada verificação consulta o banco, então um intervalo curto mantém o backend e o
  Postgres acordados. Só aumentar o intervalo não basta para eles dormirem: o pool do Hikari e os jobs do ciclo
  também geram tráfego (seção 9). Enquanto o backend dorme, os jobs `@Scheduled` (sincronização das 6h, ingestão
  de scouts) **não rodam**.
- **Ao aumentar o intervalo:** no dia seguinte, confira se o `backend` aparece como *Sleeping* no painel e se a
  sincronização das 6h rodou (`GET /api/admin/observabilidade`). Se dormiu e o job não rodou, volte para `30m`
  ou menos.

## 5. Backup diário do Postgres

`infra/backup/` tem a imagem do serviço de backup (Postgres 17 Alpine + AWS CLI) e dois scripts:

- `backup_postgres.sh`: `pg_dump --format=custom --compress=6` (já comprimido), confere o arquivo com
  `pg_restore --list`, envia para um bucket S3-compatível e apaga os backups com mais de
  `BACKUP_RETENCAO_DIAS` (14) dias, pela data no nome (`fantasy-AAAA-MM-DDTHHMMSSZ.dump`). Se falhar, manda
  alerta para `APP_ALERTAS_WEBHOOK_URL` e termina com erro.
- `restaurar_postgres.sh`: restaura um arquivo local, um `s3://...` ou o `ultimo` backup do bucket.

### Storage externo (**Passo manual**)

Recomendado: **Cloudflare R2** (10 GB grátis, sem custo de saída). Alternativa: Backblaze B2.

1. No painel da Cloudflare → *R2* → *Create bucket* (ex.: `goalfather-backups`).
2. *R2* → *Manage R2 API Tokens* → *Create API token* com permissão *Object Read & Write* só nesse bucket.
   Guarde o *Access Key ID*, o *Secret Access Key* e o endpoint `https://<conta>.r2.cloudflarestorage.com`.

### Serviço cron no Railway (**Passo manual**)

1. No projeto do Railway: *New* → *GitHub Repo* → este repositório. Nome do serviço: `backup`.
2. *Settings* → *Source* → **Root Directory** `infra/backup` (o Railway usa o `Dockerfile` dessa pasta).
3. *Settings* → *Deploy* → **Cron Schedule** `0 6 * * *` (06:00 UTC = 03:00 em Brasília, fora do horário dos
   jogos). O container roda o backup e termina; não exponha domínio para ele.
4. *Variables*:

   | Variável | Valor |
   |---|---|
   | `DATABASE_URL` | `${{Postgres.DATABASE_URL}}` (referência ao plugin Postgres) |
   | `BACKUP_S3_BUCKET` | `goalfather-backups` |
   | `BACKUP_S3_ENDPOINT` | `https://<conta>.r2.cloudflarestorage.com` |
   | `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY` | Do token do R2 |
   | `AWS_DEFAULT_REGION` | `auto` |
   | `BACKUP_RETENCAO_DIAS` | `14` (opcional) |
   | `APP_ALERTAS_WEBHOOK_URL` | O mesmo webhook do backend (alerta de falha do backup) |
   | `APP_ALERTAS_PREFIXO` | `producao` (opcional) |

5. Dispare uma vez na mão (*Deployments* → *Run now*/*Redeploy*) e confira o arquivo no bucket e o log
   `backup: concluído`.

Se o storage reclamar de checksum (Backblaze B2 com AWS CLI recente), adicione
`AWS_REQUEST_CHECKSUM_CALCULATION=when_required` e `AWS_RESPONSE_CHECKSUM_VALIDATION=when_required`.

### Backup local (sem storage)

```bash
docker build -t goalfather-backup infra/backup
docker run --rm --network host -v "$PWD/data/backup:/tmp/backup" \
  -e DATABASE_URL=postgresql://fantasy:fantasy@localhost:5432/fantasy -e BACKUP_SOMENTE_LOCAL=1 \
  goalfather-backup
```

(`data/` fica fora do git. Se o volume der erro de permissão, rode com `--user "$(id -u)"`.)

### Restauração

Ensaie num banco descartável antes de tocar em produção:

```bash
docker build -t goalfather-backup infra/backup
docker network create restauro
docker run -d --name restauro-db --network restauro -e POSTGRES_PASSWORD=x postgres:17

# Último backup do bucket (mesmas variáveis do serviço de backup)
docker run --rm --network restauro \
  -e BACKUP_S3_BUCKET -e BACKUP_S3_ENDPOINT -e AWS_ACCESS_KEY_ID -e AWS_SECRET_ACCESS_KEY -e AWS_DEFAULT_REGION=auto \
  --entrypoint /backup/restaurar_postgres.sh goalfather-backup \
  ultimo postgresql://postgres:x@restauro-db:5432/postgres

docker exec restauro-db psql -U postgres -Atc "select max(version) from flyway_schema_history"
docker rm -f restauro-db && docker network rm restauro
```

**Em produção (desastre):**

1. Pare o serviço `backend` no Railway (para ninguém escrever durante o restauro).
2. Crie um Postgres novo no projeto (ou use o atual, sabendo que o `--clean` apaga e recria as tabelas do
   backup).
3. Rode `restaurar_postgres.sh ultimo <DATABASE_URL pública do Postgres>` de uma máquina com Docker (a URL
   pública está em *Postgres* → *Connect* → *Public Network*).
4. Aponte o `backend` para o banco restaurado (se for um novo) e suba de novo. O Flyway só aplica as
   migrations que faltarem.

**Ensaio registrado (10/12/2026):** dump do Postgres do `docker-compose` (migrations V1–V4, 13 tabelas)
pela imagem `infra/backup`, envio para um S3 local (S3Mock) com a retenção apagando o arquivo de
`2026-11-01` e mantendo o de `2026-11-30`, e restauro do `ultimo` num Postgres 17 vazio. Contagens de
`flyway_schema_history`, `regra_scout`, `esquema` e das tabelas, e o MD5 do conteúdo de `regra_scout`,
iguais na origem e no destino.

## 6. Uptime check (**Passo manual**)

Use o [UptimeRobot](https://uptimerobot.com) (plano grátis, checagem a cada 5 min) ou o
[Better Stack](https://betterstack.com/uptime):

1. *New monitor* → tipo **HTTP(s) - Keyword**.
2. URL: `https://<dominio-do-front>/actuator/health`. Pelo domínio do front a checagem cobre o nginx do
   front, o backend e o banco (o health mostra `db`).
3. Palavra-chave: `"status":"UP"` (alerta se **não** existir). Intervalo: 5 min.
4. Contatos de alerta: e-mail e, se quiser, o webhook do Discord (*Integrations* → *Discord*, ou um
   *Webhook* com corpo `{"content": "*monitorFriendlyName* está *alertTypeFriendlyName*"}`).
5. Opcional: um segundo monitor tipo **HTTP(s)** na raiz do front (`https://<dominio-do-front>/`).

## 7. Checklist de produção

- [ ] `APP_ALERTAS_WEBHOOK_URL` (e/ou Telegram) e `APP_ALERTAS_PREFIXO=producao` no serviço `backend`
- [ ] Bucket R2 e token criados
- [ ] Serviço `backup` com root `infra/backup`, cron `0 6 * * *` e variáveis da seção 5
- [ ] Primeiro backup conferido no bucket e restauração ensaiada num banco descartável
- [ ] Monitor de uptime em `/actuator/health` com alerta
- [ ] Falha simulada de job em staging gerou alerta em menos de 5 min
- [ ] Limite de gasto do workspace e tetos de memória dos serviços conferidos (seção 9)

## 8. Memória da JVM

No Railway a RAM é cobrada pelo uso, e sem limite a JVM cresce até perto do limite da réplica. Por
isso a imagem do backend (`backend/Dockerfile`) e o perfil `prod` fixam limites explícitos (#47). Meta:
até ~512 MB de RSS em regime normal.

| Onde | Valor padrão | Para quê |
|---|---|---|
| `JAVA_OPTS` (imagem) | `-Xms64m -Xmx256m` | Heap mínimo e máximo |
| | `-XX:+UseSerialGC` | Coletor simples; devolve memória ao SO mais fácil que o G1 |
| | `-XX:MaxMetaspaceSize=128m -XX:ReservedCodeCacheSize=64m -Xss512k` | Metaspace, código JIT e pilha por thread |
| | `-XX:+ExitOnOutOfMemoryError` | Sem memória, o processo cai e o Restart Policy sobe de novo |
| `TOMCAT_THREADS_MAX` / `TOMCAT_THREADS_MIN` | `20` / `2` | Threads do Tomcat (o padrão do Tomcat é 200) |
| `DB_POOL_SIZE` / `DB_POOL_MIN_IDLE` | `3` / `1` | Pool do Hikari. Com `1`, fica ao menos 1 conexão ociosa; com `0`, o backend pode dormir (seção 9) |

Medição local (`docker compose` com o backend em `mem_limit: 512m`, sincronização pelo cache,
importação do Cartola e 300 requisições com 30 simultâneas): subida em ~20 s, RSS ~295 MB parado e
~356 MB depois da carga, sem `OutOfMemoryError`. Com o `JAVA_OPTS` antigo
(`-XX:MaxRAMPercentage=75`, réplica de 8 GB) foram ~374 MB parado e ~476 MB depois da mesma carga.

### Como medir

- **Railway → serviço `backend` → Metrics**: memória (RSS do container), média e pico das últimas 24 h.
- **Heap e GC**: a JRE da imagem não traz `jcmd`. Acrescente `-Xlog:gc:stdout` ao `JAVA_OPTS`
  temporariamente; cada coleta sai no log com o heap antes/depois (ex.: `Pause Young (Allocation Failure) 90M->40M(120M)`).
  Tire a opção depois de medir.
- **Falta de memória**: procure `OutOfMemoryError` nos logs (`@log.level:ERROR`) e reinícios do serviço.
- **Code cache cheio**: se aparecer `CodeCache is full. Compiler has been disabled` no log, o JIT para de
  compilar e o backend fica lento. Suba `-XX:ReservedCodeCacheSize` (ex.: `96m`) pelo `JAVA_OPTS`.

### Como ajustar sem novo build

Todos os valores vêm de variáveis de ambiente do serviço `backend` no Railway; mudar a variável faz
só um redeploy, sem rebuild da imagem.

- **`JAVA_OPTS`** substitui **todas** as opções da JVM do `Dockerfile`. Copie a linha inteira e mude só o
  que precisa, por exemplo `-Xmx384m` se a importação do Cartola ou a ingestão de scouts der
  `OutOfMemoryError`.
- **`TOMCAT_THREADS_MAX`**, **`TOMCAT_THREADS_MIN`**, **`DB_POOL_SIZE`** e **`DB_POOL_MIN_IDLE`** ajustam o
  Tomcat e o Hikari (perfil `prod`). `DB_POOL_MIN_IDLE=0` deixa o backend dormir no
  Serverless, e aí os jobs `@Scheduled` não rodam: use só sem rodadas em andamento (seção 9).
- **Replica Limit** (**Passo manual**): em *backend → Settings → Scale → Replica Limits*, limite a memória
  do backend a 1 GB como teto de segurança, acima do RSS esperado (ver seção 9).

## 9. Custos no Railway

Plano **Hobby**: US$ 5/mês com US$ 5 de uso incluso. RAM, CPU, volume e egress são cobrados pelo uso
real, por minuto (em 10/12/2026: RAM US$ 0,000231 por GB·min, ~US$ 10 por GB/mês; CPU US$ 0,000463 por
vCPU·min). O teto de memória de um serviço **não** é cobrado: ele só limita até onde o uso pode ir. Quem
pesa na conta é a RAM do backend (~85% do custo do projeto antes da seção 8).

### Limite de gasto (**Passo manual**)

Em *Workspace → Usage → Update limits*:

| Limite | Valor | Efeito |
|---|---|---|
| Hard limit (compute) | US$ 10 | **Para todos os recursos do workspace**, inclusive os outros projetos da conta |
| Email alert (compute) | US$ 5 | E-mail ao passar do uso incluso no Hobby |

### Tetos de memória por serviço (**Passo manual**)

Em *serviço → Settings → Scale → Replica Limits* (o mínimo é 0,5 GB; cada mudança faz um redeploy):

| Serviço | Teto | Uso típico |
|---|---|---|
| `backend` | 1 GB (depois do deploy da seção 8) | ~300–360 MB com os limites da seção 8 |
| `Postgres` | 1 GB | ~65 MB |
| `frontend` | 0,5 GB | ~10 MB (nginx) |

Não aplique o teto de 1 GB no backend antes dos limites da seção 8: com o `JAVA_OPTS` antigo ele chegava
perto de 1 GB e seria morto por falta de memória.

### Serverless

Decisão de 10/12/2026: **Serverless ligado nos três serviços** enquanto não há uso real (ver #48).

- **frontend**: dorme quando ninguém acessa; a primeira visita demora um pouco mais.
- **backend** e **Postgres**: com o pool padrão do Hikari não dormem de verdade. Medido em 16/12/2026, sem
  nenhum acesso HTTP: o Postgres era desligado a cada ~5 min e subia de novo segundos depois (11 a 12 vezes por
  hora), porque o backend reabria a conexão. As causas no pool:
  - `DB_POOL_MIN_IDLE=1` (padrão) repõe a conexão derrubada e acorda o Postgres. No log do backend aparece
    `HikariPool-1 - Failed to validate connection ... This connection has been closed`.
  - O keepalive do Hikari (2 min por padrão) gera tráfego de saída contínuo no backend.

Para deixar os dois dormirem, no serviço `backend` (as duas variáveis do pool foram aplicadas em 16/12/2026):

| Variável | Sem uso real | Com mercado ou rodadas |
|---|---|---|
| `DB_POOL_MIN_IDLE` | `0` | remover (padrão `1`) |
| `SPRING_DATASOURCE_HIKARI_KEEPALIVE_TIME` | `0` (desliga) | remover (padrão de 2 min) |
| `APP_CICLO_JOBS` | `false` | `true` |
| `APP_OBSERVABILIDADE_VERIFICACOES` | `false`, ou intervalo longo | `true`, intervalo da seção 4 |

- Os jobs da tabela consultam o banco (o `ciclo-fechamento`, a cada 1 min): ligados, acordam o Postgres mesmo com o
  pool zerado.
- Com o backend dormindo, nenhum job `@Scheduled` roda (sincronização das 6h, scouts, fechamento e apuração).
- O primeiro acesso depois do sono demora mais (sobem a JVM e o Postgres) e pode falhar.
- Com mercado ou rodadas, além de voltar as variáveis, **desligue o Serverless no backend e no Postgres**: se o
  Postgres dormir, derruba a requisição ou o job que estiver em andamento.
- Para conferir: os dois devem aparecer como *Sleeping* no painel depois de alguns minutos sem acesso, e o log do
  Postgres não deve repetir `received fast shutdown request` a cada ~5 min.
- Um monitor de uptime (seção 6) acessando o app a cada 5 min mantém frontend e backend acordados.

Rever essa decisão na abertura do mercado e das rodadas.

### Como acompanhar

*Workspace → Usage → fantasygoalfather → View Cost by Service* mostra RAM, CPU, egress e volume
acumulados por serviço. Compare o custo diário antes e depois de cada ajuste; a meta é o projeto ficar
abaixo de US$ 5/mês.
