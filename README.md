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

Pré-requisitos: Java 21, Node 22, Docker.

```bash
cp .env.example .env                      # preencha o que precisar (ex.: API_FOOTBALL_KEY)
docker compose up -d                      # Postgres
(cd backend && ./mvnw spring-boot:run)    # API em http://localhost:8080 (Swagger em /swagger-ui/index.html)
(cd frontend && npm ci && npm run dev)    # app em http://localhost:5173
```

Detalhes em [backend/README.md](backend/README.md) e [frontend/README.md](frontend/README.md).

## Validação

```bash
(cd backend && ./mvnw verify)
(cd frontend && npm run lint && npm test -- --run && npm run build)
```

Stack: Spring Boot 3 (Java 21) + PostgreSQL · React + Vite + TypeScript · Railway · dados via API-Football.
