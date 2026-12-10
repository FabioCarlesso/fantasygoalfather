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
| `DB_POOL_SIZE`                                             | prod   | `5`                    | Tamanho do pool Hikari                      |
| `SPRINGDOC_ENABLED`                                        | prod   | `true`                 | Liga/desliga Swagger UI e `/v3/api-docs`    |
| `APP_CORS_ALLOWED_ORIGINS`                                 | todos  | `http://localhost:5173,http://localhost:4173` | Origens autorizadas a chamar o backend direto (CORS) |
| `APP_ADMIN_USUARIO`, `APP_ADMIN_SENHA`                     | todos  | vazio                  | Primeiro ADMIN (login com senha), criado na subida se a liga ainda não tem nenhum ADMIN. Só vale na criação |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`                 | todos  | vazio (Google desligado) | OAuth client do Google. Opcional: sem ele só há login com usuário e senha |
| `APP_ADMIN_EMAILS`                                         | todos  | vazio                  | E-mails que entram como ADMIN pelo Google, mesmo sem cadastro (separados por vírgula) |
| `APP_URL_PUBLICA`                                          | todos  | vazio (origem da requisição) | Endereço do front usado nos links de ativação |
| `APP_ALERTAS_WEBHOOK_URL`                                  | todos  | vazio (só log)         | Webhook do Discord para os alertas |
| `APP_ALERTAS_TELEGRAM_TOKEN`, `APP_ALERTAS_TELEGRAM_CHAT_ID` | todos | vazio (só log)        | Bot do Telegram para os alertas |
| `APP_ALERTAS_PREFIXO`                                      | todos  | `goalfather`           | Prefixo dos alertas (identifica o ambiente) |
| `APP_ALERTAS_COTA_PERCENTUAL`                              | todos  | `80`                   | Percentual da cota diária da API-Football que dispara o alerta |
| `APP_OBSERVABILIDADE_VERIFICACOES`                         | todos  | `true`                 | Verificação a cada 5 min de jobs atrasados e da cota |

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
| GET | `/api/regras` | Configuração do jogo, pesos dos scouts e esquemas com vagas por posição |
| PUT | `/api/admin/regras/config` | ADMIN: altera os parâmetros do jogo |
| PUT | `/api/admin/regras/scouts/{codigo}` | ADMIN: altera descrição, peso e posições de um scout |

**Paginação:** `?page=0&size=20&sort=campo,asc` (máximo de 200 por página). Resposta:
`{"content": [...], "page": {"size", "number", "totalElements", "totalPages"}}`.

**Regras:** os seeds da `V3__regras.sql` seguem `docs/REGRAS.md`, e o teste
`RegrasSeedContraDocumentoTests` lê o documento e falha se os dois divergirem. Alterações feitas pelo ADMIN
valem para os cálculos seguintes, sem deploy.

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
- **Cota da API-Football:** a guarda de cota implementa `ConsumoCota` (`consumoHoje()`, `limiteDiario()`).
  A cada 5 min, ao atingir 80% do limite, sai um alerta por dia (UTC). Sem implementação, nada acontece.
- `@EnableScheduling` fica em `ObservabilidadeConfig`; o perfil `test` desliga as verificações agendadas.

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/admin/observabilidade` | ADMIN | Jobs (intervalo máximo, última execução, atrasado), 20 últimas execuções, cota do dia e canais de alerta |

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
| `escalacao` | Formação, orçamento e capitão; trava no fechamento do mercado           |
| `liga`      | Pontos corridos, mata-mata e rankings                                   |
| `conta`     | Autenticação e perfil                                                   |
| `admin`     | Correções de scouts, reprocessamento, abrir/fechar mercado              |
| `config`    | Configurações transversais (segurança, OpenAPI)                         |
| `observabilidade` | Execução monitorada de jobs, alertas, verificação de agenda e de cota |
| `shared`    | Código compartilhado (tratamento de erros etc.)                         |
