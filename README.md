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
| [CONTRIBUTING.md](CONTRIBUTING.md) | Fluxo de branches, commits, PRs e padrões |
| [scripts/README.md](scripts/README.md) | Arquivo da API do Cartola |

## Estrutura

```
backend/    Spring Boot 3.5 (Java 21) + PostgreSQL + Flyway
frontend/   React 19 + Vite + TypeScript + Tailwind v4 (PWA)
docs/       plano, roteiro, regras, design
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

Detalhes em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).

## Validação

```bash
(cd backend && ./mvnw verify)
(cd frontend && npm run lint && npm test -- --run && npm run build)
```

Protótipo navegável (celular e web): abra [docs/design/prototipo/index.html](docs/design/prototipo/index.html) no navegador.

Stack: Spring Boot 3 (Java 21) + PostgreSQL · React + Vite + TypeScript · Railway · dados via API-Football.
