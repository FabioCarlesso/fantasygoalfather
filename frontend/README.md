# Frontend do Goalfather

PWA mobile-first em **React 19 + Vite + TypeScript (strict)**, com Tailwind CSS v4 sobre os tokens do
design system. Nome provisório: **Goalfather**, "O fantasy da Garela".

## Como rodar

Requisitos: Node 22 e npm 10.

```bash
cd frontend
cp .env.example .env.local   # opcional: ajuste a URL da API
npm ci
npm run dev                  # http://localhost:5173
```

O backend é opcional para abrir o app. Se ele estiver fora do ar, a Início mostra "Servidor offline"
e o resto funciona normalmente.

## Scripts

| Script                            | O que faz                                                                                      |
| --------------------------------- | ---------------------------------------------------------------------------------------------- |
| `npm run dev`                     | Servidor de desenvolvimento do Vite                                                            |
| `npm run build`                   | Checagem de tipos (`tsc -b`) e build de produção em `dist/` (inclui service worker e manifest) |
| `npm run preview`                 | Serve o build de `dist/` localmente (http://localhost:4173)                                    |
| `npm run lint`                    | ESLint (flat config: typescript-eslint, react-hooks, react-refresh)                            |
| `npm test`                        | Vitest + Testing Library em jsdom (modo watch; use `npm test -- --run` no CI)                  |
| `npm run format` / `format:check` | Prettier                                                                                       |
| `npm run generate-pwa-assets`     | Gera os ícones PNG do PWA a partir de `public/logo.svg`                                        |

## Variáveis de ambiente

| Variável       | Padrão                  | Descrição                                                       |
| -------------- | ----------------------- | --------------------------------------------------------------- |
| `VITE_API_URL` | `http://localhost:8080` | URL base do backend Spring Boot. Usada por `src/api/client.ts`. |

As variáveis `VITE_*` são embutidas no bundle no momento do build. Não coloque segredos nelas.

## Estrutura

```
frontend/
├── index.html              # aplica o tema salvo antes da primeira pintura
├── vite.config.ts          # React, Tailwind, PWA (manifest pt-BR) e config do Vitest
├── pwa-assets.config.ts    # config do gerador de ícones
├── public/                 # logo.svg, favicon e ícones PNG do PWA (gerados e versionados)
└── src/
    ├── main.tsx            # fontes (@fontsource), CSS global e render
    ├── App.tsx             # QueryClientProvider + RouterProvider
    ├── routes.tsx          # rotas: /, /mercado, /escalacao, /liga, /admin, /login e 404
    ├── index.css           # Tailwind + mapeamento dos tokens (@theme)
    ├── styles/tokens.css   # GERADO, não edite (veja abaixo)
    ├── api/                # cliente HTTP (getHealth) e QueryClient
    ├── components/         # Layout, TopBar, BottomNav, ThemeToggle, HealthBadge...
    ├── pages/              # páginas (por enquanto placeholders)
    ├── theme/              # tema claro/escuro/sistema (data-theme + localStorage)
    └── test/               # setup do Vitest e helpers de render
```

## Tokens de design

A fonte da verdade é `docs/design/tokens.json`. O arquivo `src/styles/tokens.css` é **gerado** a partir
dele e não deve ser editado à mão:

```bash
python3 docs/design/gerar_tokens.py   # rodar na raiz do repositório
```

O `tokens.css` define variáveis CSS (`--color-*`, `--space-*`, `--radius-*`...) para o tema claro, o tema
escuro via `prefers-color-scheme` e o `[data-theme='dark'|'light']` no `<html>`. Em `src/index.css`, um
bloco `@theme inline` liga essas variáveis ao Tailwind. Assim, utilities como `bg-surface`,
`text-primary`, `rounded-md`, `p-4`, `shadow-sm` e `min-h-touch` usam os tokens, e o modo escuro funciona
sem classes `dark:`. A paleta padrão do Tailwind está desligada: só existem as cores do design system,
incluindo `status-provavel`, `status-duvida`, `status-suspenso`, `status-contundido` e `status-nulo`.
O espaçamento `0–8` segue a escala `space` dos tokens. Os outros valores usam a escala padrão do Tailwind.

O tema (claro, escuro ou sistema) é escolhido no topo do app e salvo em `localStorage`
(`goalfather:tema`). "Sistema" remove o `data-theme` e segue a preferência do aparelho.

## PWA

O `vite-plugin-pwa` usa `registerType: 'autoUpdate'` e gera `manifest.webmanifest` (pt-BR, `display: standalone`,
`theme_color` #17663F) e o service worker no build. Os ícones (`pwa-64x64`, `pwa-192x192`, `pwa-512x512`,
`maskable-icon-512x512`, `apple-touch-icon-180x180`, `favicon.ico`) estão em `public/`. Quando o logo
definitivo (`docs/design/logo.svg`) existir, copie-o para `public/logo.svg` e rode
`npm run generate-pwa-assets`.
