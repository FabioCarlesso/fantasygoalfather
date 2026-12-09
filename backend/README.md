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
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`                 | todos  | `nao-configurado` (obrigatórias em prod) | OAuth client do Google (login) |
| `APP_ADMIN_EMAILS`                                         | todos  | vazio                  | E-mails que entram como ADMIN (separados por vírgula); valem como convite |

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

## Segurança e login (#9)

- **Login com Google** (OAuth2/OIDC, `spring-boot-starter-oauth2-client`). O fluxo começa em
  `/oauth2/authorization/google` e volta em `/login/oauth2/code/google`.
- **Acesso restrito ao grupo:** só entra quem tem conta, foi convidado (tabela `convite`) ou está em
  `APP_ADMIN_EMAILS` (entra como ADMIN). E-mail não convidado volta para `/login?erro=nao-convidado`
  sem criar conta. Remover um convite não remove a conta de quem já entrou.
- **Sessão** em cookie `JSESSIONID` HttpOnly, `SameSite=Lax` (`Secure` em prod), 7 dias. O front chama
  o backend **pela mesma origem**: o nginx do front (prod) e o Vite (dev) fazem proxy de `/api`,
  `/actuator`, `/oauth2`, `/login/oauth2` e `/logout`. Por isso o backend usa
  `server.forward-headers-strategy=framework`: o `redirect_uri` do Google sai com o domínio do front.
  As sessões ficam em memória: um redeploy desloga todo mundo (basta entrar de novo).
- **CSRF** ligado: o token vai no cookie `XSRF-TOKEN` e volta no cabeçalho `X-XSRF-TOKEN` (o
  `apiFetch` do front faz isso).
- **Rotas:** `/actuator/health`, Swagger e `/v3/api-docs` são públicos; `/api/admin/**` exige ADMIN;
  o resto exige login. Sem sessão a API responde **401** (nunca redireciona).

| Endpoint | Acesso | Descrição |
|---|---|---|
| `GET /api/me` | logado | Usuário logado (`id`, `nome`, `email`, `foto`, `papel`) |
| `GET /api/admin/convites` | ADMIN | Lista os convites |
| `POST /api/admin/convites` | ADMIN | Convida `{"email": "..."}` (409 se já convidado) |
| `DELETE /api/admin/convites/{id}` | ADMIN | Remove um convite |
| `POST /logout` | logado | Invalida a sessão (204) |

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
| `shared`    | Código compartilhado (tratamento de erros etc.)                         |
