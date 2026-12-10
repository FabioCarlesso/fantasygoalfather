# fantasygoalfather

**Goalfather**: fantasy game do Brasileirão para o grupo de amigos da liga #Garela_afc, criado para substituir o Cartola FC.
A Globo anunciou o fim do Cartola em 09/12/2026. Estreia prevista: **rodada 1 do Brasileirão 2027 (27/01/2027)**.

## Documentação

| Documento | Conteúdo |
|---|---|
| [docs/PLANO.md](docs/PLANO.md) | Plano de construção, arquitetura e modelo de dados |
| [docs/ROTEIRO.md](docs/ROTEIRO.md) | Roteiro de execução em ondas (issues, dependências, caminho crítico) |
| [docs/REGRAS.md](docs/REGRAS.md) | Regras do jogo (pontuação, capitão, mercado, premiações) |
| [docs/API-FOOTBALL.md](docs/API-FOOTBALL.md) | Fonte de dados e mapeamento de scouts |
| [docs/design/](docs/design/README.md) | Identidade visual, tokens, componentes e fluxos |
| [docs/OPERACAO.md](docs/OPERACAO.md) | Operação em produção: logs, alertas, backup/restauração e uptime |
| [CONTRIBUTING.md](CONTRIBUTING.md) | Fluxo de branches, commits, PRs e padrões |
| [scripts/README.md](scripts/README.md) | Arquivo da API do Cartola |

## Estrutura

```
backend/    Spring Boot 3.5 (Java 21) + PostgreSQL + Flyway
frontend/   React 19 + Vite + TypeScript + Tailwind v4 (PWA)
docs/       plano, roteiro, regras, design
infra/      serviço cron de backup do Postgres (Railway)
scripts/    arquivo do Cartola e spike da API-Football
data/       dados baixados (fora do git)
```

## Rodando localmente

### Tudo com Docker (só precisa de Docker)

```bash
cp .env.example .env              # opcional: API_FOOTBALL_KEY
docker compose up -d --build      # Postgres + backend + frontend
```

- App: http://localhost:3000
- API: http://localhost:8080 (Swagger em `/swagger-ui/index.html`, saúde em `/actuator/health`)
- `docker compose down` derruba tudo, mas mantém os dados do banco no volume.

### Desenvolvimento com hot reload

Pré-requisitos: Java 21, Node 22, Docker.

```bash
docker compose up -d postgres             # só o banco no Docker
(cd backend && ./mvnw spring-boot:run)    # API em http://localhost:8080
(cd frontend && npm ci && npm run dev)    # app em http://localhost:5173
```

As mesmas imagens (`backend/Dockerfile`, `frontend/Dockerfile`) servem para o deploy no Railway, que injeta a variável `PORT`.

### Login

O app é fechado para o grupo: não há auto-cadastro. O ADMIN cadastra cada participante e manda pelo
WhatsApp um link de uso único, com o qual a pessoa cria a própria senha. O front chama o backend pela
mesma origem: o nginx do front (Docker/Railway) e o Vite (dev) fazem proxy de `/api`, `/actuator`,
`/oauth2`, `/login/oauth2` e `/logout`. Por isso abra sempre o **endereço do front** (`:3000` no Docker,
`:5173` em dev), nunca o `:8080`, para entrar.

**Primeiro acesso (admin inicial):**

1. No `.env` (ou nas variáveis do serviço `backend` no Railway), defina `APP_ADMIN_USUARIO` e
   `APP_ADMIN_SENHA` (mínimo de 8 caracteres). Na subida, o backend cria esse ADMIN se a liga ainda não
   tem nenhum ADMIN.
2. Entre com esse usuário e senha, troque a senha em **Minha conta** (clique no seu nome) e remova
   `APP_ADMIN_SENHA` das variáveis.
3. Em **Administração → Participantes**, cadastre cada amigo e mande o link pelo botão "Enviar no WhatsApp".

#### Login com Google (opcional)

Sem `GOOGLE_CLIENT_ID` o app sobe normalmente (inclusive em produção) e o botão "Entrar com Google" não
aparece. Quem tem Gmail cadastrado pelo ADMIN pode entrar também pelo Google. Para habilitar:

1. No [Google Cloud Console](https://console.cloud.google.com/apis/credentials), crie um **ID do cliente OAuth** do tipo
   *Aplicativo da Web* (a tela de consentimento pode ficar em modo *Teste*, com os e-mails do grupo como usuários de teste).
2. Em **URIs de redirecionamento autorizados**, cadastre o callback no domínio do front:
   - `http://localhost:5173/login/oauth2/code/google` (dev com Vite)
   - `http://localhost:3000/login/oauth2/code/google` (Docker)
   - `https://<dominio-do-front>/login/oauth2/code/google` (Railway)
3. No `.env`, preencha `GOOGLE_CLIENT_ID` e `GOOGLE_CLIENT_SECRET`. Opcionalmente, `APP_ADMIN_EMAILS`
   com o seu Gmail, para entrar como ADMIN pelo Google sem cadastro.

Detalhes em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).

## Validação

```bash
(cd backend && ./mvnw verify)
(cd frontend && npm run lint && npm test -- --run && npm run build)
```

Protótipo navegável (celular e web): abra [docs/design/prototipo/index.html](docs/design/prototipo/index.html) no navegador.

Stack: Spring Boot 3 (Java 21) + PostgreSQL · React + Vite + TypeScript · Railway · dados via API-Football.
