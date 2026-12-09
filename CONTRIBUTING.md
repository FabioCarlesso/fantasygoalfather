# Como contribuir

## Fluxo de trabalho

1. **Escolha uma issue** do [roteiro](docs/ROTEIRO.md). Comece pelas que estão com todas as dependências (*Depende de*) fechadas, priorizando 🔴 `caminho-critico` > 🟠 `lancamento` > demais.
2. **Crie uma branch** a partir da `main` atualizada:
   - `<tipo>/<numero-issue>-<slug>`, por exemplo `feat/13-sync-api-football` ou `fix/42-capitao-duplicado`
   - Tipos: `feat`, `fix`, `refactor`, `docs`, `test`, `chore`, `infra`
   - Para entregar uma onda inteira, use `chore/onda-<n>-<slug>`
3. **Commits** no imperativo, em português, com prefixo do tipo: `feat: adicionar ranking da rodada`. Referencie a issue no corpo (`Refs #24`).
4. **Abra um PR** usando o template:
   - `Closes #n` para issues concluídas e `Refs #n` para avanço parcial.
   - O PR só é mergeado com CI verde e revisão.
   - Nunca faça commit direto na `main`, nem force-push em branch compartilhada.
5. **Feche a issue** pelo merge do PR e marque o checkbox na issue de acompanhamento (#34).

## Modelo de ondas

As issues estão agrupadas em **ondas** (milestones `Onda N – ...`, labels `onda-N`):

- Issues da mesma onda **podem ser feitas em paralelo**.
- As ondas **não são barreiras**: uma issue pode começar assim que as suas dependências fecharem.
- Issues da mesma onda que tocam o mesmo repositório podem ir juntas em um PR. Nesse caso, liste todas no `Closes`.

Detalhes, grafo de dependências e caminho crítico: [docs/ROTEIRO.md](docs/ROTEIRO.md).

## Padrões de código

- **Geral:** `.editorconfig` na raiz (UTF-8, LF, 2 espaços; 4 para Java e Python).
- **Backend** (`backend/`): Spring Boot 3, Java 21, Maven Wrapper.
  - Pacotes por módulo de domínio (`catalogo`, `pontuacao`, `mercado`...).
  - Migrations Flyway versionadas; nunca edite uma migration já mergeada.
  - Testes de integração com Testcontainers.
- **Frontend** (`frontend/`): React + TypeScript strict, ESLint + Prettier, Vitest.
  - Estilos só via tokens do design system: edite `docs/design/tokens.json` e rode `python3 docs/design/gerar_tokens.py`.
- **Regras do jogo:** valores de pontuação e configuração ficam em tabela e seguem [docs/REGRAS.md](docs/REGRAS.md). Nada de número mágico no código.
- **Segredos:** nunca no repositório. Use `.env` (ignorado) a partir do `.env.example`.

## Validação antes do PR

| Área | Comando |
|---|---|
| Backend | `cd backend && ./mvnw verify` |
| Frontend | `cd frontend && npm run lint && npm test -- --run && npm run build` |

A CI ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) roda os mesmos comandos em todo PR e push na `main`, e também constrói as imagens Docker do deploy:

- `backend.yml` roda só quando `backend/**` muda, e `frontend.yml` só quando `frontend/**` muda.
- O check **CI ok** junta o resultado dos dois (área pulada conta como sucesso) e é o único status obrigatório na proteção da `main`.
