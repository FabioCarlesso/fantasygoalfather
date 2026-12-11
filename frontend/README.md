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

O Vite faz proxy de `/api`, `/actuator`, `/oauth2`, `/login/oauth2` e `/logout` para o backend
(`BACKEND_URL`, padrão `http://localhost:8080`), então front e API ficam na mesma origem e o cookie de
sessão funciona. Todas as telas exigem login (exceto `/login`, `/ativar`, `/privacidade` e a apresentação): sem backend, o app mostra
"Não foi possível falar com o servidor" com o botão "Tentar de novo". Para entrar, veja
"Login" no README da raiz (admin inicial com `APP_ADMIN_USUARIO` e `APP_ADMIN_SENHA`).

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

| Variável       | Onde                      | Padrão                  | Descrição                                                                            |
| -------------- | ------------------------- | ----------------------- | ------------------------------------------------------------------------------------ |
| `BACKEND_URL`  | Vite (dev/preview)        | `http://localhost:8080` | Destino do proxy do Vite. Lida pelo `vite.config.ts`, não vai para o bundle          |
| `BACKEND_URL`  | container nginx (runtime) | `http://backend:8080`   | Destino do proxy do nginx. No Railway, a URL privada do backend                      |
| `VITE_API_URL` | build                     | vazio (mesma origem)    | URL base da API em `src/api/client.ts`. Deixe vazia: o login depende da mesma origem |

As variáveis `VITE_*` são embutidas no bundle no momento do build. Não coloque segredos nelas.

### Autenticação

- `src/api/conta.ts`: `getMe` (`/api/me`, `null` se 401), login com usuário e senha, ativação por
  link, troca de senha, `logout` e a URL do login com Google.
- `src/api/usuarios.ts`: gestão de participantes pelo ADMIN (`/api/admin/usuarios`).
- `src/auth/useMe.ts`: hooks `useMe`, `useOpcoesLogin`, `useLogin`, `useAtivar` e `useLogout`
  (react-query, chave `['me']`).
- `src/auth/RequireAuth.tsx` e `RequireAdmin.tsx`: guardas de rota usados em `routes.tsx`.
- Apresentação pública (#56, `ApresentacaoPage`): em `/` para quem não está logado (o `RequireAuth`
  a mostra no lugar do redirect para `/login`; logado, `/` continua sendo o Início) e em `/sobre` para
  qualquer um. Explica o jogo, resume as regras e leva ao login. As tags Open Graph e o `noindex`
  ficam no `index.html`; a imagem `public/og.png` é gerada por `docs/design/og/gerar_og.sh`.
- Telas: `/login` (usuário e senha; Google só se o backend tiver), `/ativar?token=` (criar senha pelo
  link do ADMIN), `/conta` (dados e troca de senha) e `/admin/usuarios` (participantes, com "copiar
  link" e "enviar no WhatsApp").
- Painel do ADMIN (#22), em `src/pages/admin/` e `src/api/admin.ts`: `/admin` (menu), `/admin/rodada`
  (mercado, apuração, consolidação), `/admin/partidas/:id` (resultado e grade de scouts),
  `/admin/atletas` (status), `/admin/saude` e `/admin/auditoria`.
- `src/components/DialogoConfirmacao.tsx`: confirmação de ações destrutivas (não use
  `window.confirm`).
- `src/auth/convitePendente.ts`: guarda em `localStorage` o convite de liga aberto sem login; o `RequireAuth`
  o retoma quando o login cai em `/` (Google e ativação).
- `src/components/UserMenu.tsx`: foto/iniciais e nome (link para `/conta`) e botão Sair.
- O `apiFetch` aceita `json` (corpo JSON) e o `ApiError` traz o `detail` do Problem Details em
  `detalhe`; `mensagemDeErro(erro, padrao)` escolhe a mensagem para o usuário.
- O `apiFetch` manda o cookie de sessão e, em métodos que alteram estado, o cabeçalho `X-XSRF-TOKEN`
  com o token do cookie `XSRF-TOKEN`.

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
    ├── routes.tsx          # rotas: /sobre (apresentação), /login, /ativar e /privacidade (PublicLayout) e, no AppShell, /, /mercado, /escalacao, /parciais, /liga, /liga/times/:id, /liga/convite/:token, /liga/gestao (ADMIN), /conta, /admin e subrotas (RequireAdmin) e 404
    ├── index.css           # Tailwind + mapeamento dos tokens (@theme)
    ├── styles/tokens.css   # GERADO, não edite (veja abaixo)
    ├── api/                # cliente HTTP (apiFetch, getHealth, conta, usuarios) e QueryClient
    ├── auth/               # useMe, RequireAuth, RequireAdmin, regra de senha
    ├── components/         # AppShell, TopBar, BottomNav, Sidebar, Card, SplitView, UserMenu, ThemeToggle...
    ├── layout/             # breakpoint web (900 px), useIsWeb/useMediaQuery e itens da navegação
    ├── escalacao/          # mercado e escalação: telas, rascunho, validação e relógio do mercado
    ├── pages/              # páginas (uma por rota)
    ├── theme/              # tema claro/escuro/sistema (data-theme + localStorage)
    └── test/               # setup do Vitest e helpers de render
```

## Layout responsivo (#37)

O `AppShell` envolve as telas logadas e troca de layout em **900 px** (`useIsWeb`, via `matchMedia`,
sem recarregar):

- **< 900 px:** cabeçalho com logo, patrimônio e botão de tema compacto; navegação inferior com 5 itens
  (Início, Mercado, Escalação, Parciais, Liga) respeitando `safe-area-inset-bottom`.
- **≥ 900 px:** barra lateral fixa com logo, navegação, patrimônio, saldo e tema; conteúdo até 1180 px.

Componentes para as telas: `PageHeader`, `Card` e `SplitView` (duas colunas na web, uma no celular).
O menu do usuário entra por `<AppShell userMenu={...} />`. O `/login` usa o `PublicLayout` (página
cheia, fora do shell). Patrimônio e saldo vêm de `usePatrimonio`
(`src/escalacao/`): os do time e da escalação, já contando o rascunho; sem time, aparece um traço.
Nos testes, `mockViewport(largura)` (`src/test/viewport.ts`) simula a largura e o redimensionamento.

## Mercado e escalação (#21)

`/mercado` e `/escalacao` usam a mesma `TelaMontagem` (`src/escalacao/`). No celular, cada rota mostra uma
parte; na web (≥ 900 px), campo e mercado ficam lado a lado no `SplitView`. Quem ainda não tem time
(404 `TIME_INEXISTENTE`) cria um ali mesmo.

- **Rascunho** (`rascunho.ts` e `useRascunho`): fica no cache do react-query, então sobrevive à navegação
  entre as telas. Vale só para o time e a rodada em que começou; some ao salvar, ao sair da conta ou ao
  recarregar a página.
- **Validação** (`validador.ts`): espelho puro do `ValidadorEscalacao` do backend, com os mesmos códigos e
  mensagens. **Mudou lá, mude aqui.** O motivo de bloqueio de cada atleta sai da própria validação.
- **Preços**: os do mercado atual, mesmo para quem já estava escalado. O mercado inteiro é baixado (páginas
  de 200) e filtrado no cliente.
- **Fechamento** (`useMercado`): a contagem desconta a diferença para o relógio do servidor (`agora`) e
  trava a tela ao zerar; um 423 ao salvar também trava.
- **Início**: `src/components/PrazoMercado.tsx` busca os próprios dados e pode ser usado em qualquer tela.

Nos testes, `src/test/jogo.ts` traz times, regras e mercado de exemplo (`rotasDoJogo()` para o `mockLogado`).

## Liga (#24)

`src/api/ligas.ts` tem as consultas. `/` resume a primeira liga do usuário; `/liga` tem as abas Geral e Rodada
(lista no celular, tabela na web); `/liga/times/:id?rodada=` mostra o time de um participante (a escalação fica
escondida com o mercado aberto); `/liga/gestao` é do ADMIN (criar, link de convite e membros).

## Parciais (#25)

`/parciais` usa `src/api/parciais.ts` e busca de novo a cada 60 s só com a rodada em andamento. Os scouts abrem ao
tocar no celular e ficam abertos na web, com a legenda dos pesos (`GET /api/regras`) ao lado.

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

O tema (claro, escuro ou sistema) é escolhido no shell (cabeçalho no celular, barra lateral na web) e salvo em `localStorage`
(`goalfather:tema`). "Sistema" remove o `data-theme` e segue a preferência do aparelho.

## PWA

O `vite-plugin-pwa` usa `registerType: 'autoUpdate'` e gera `manifest.webmanifest` (pt-BR, `display: standalone`,
`theme_color` #17663F) e o service worker no build. Os ícones (`pwa-64x64`, `pwa-192x192`, `pwa-512x512`,
`maskable-icon-512x512`, `apple-touch-icon-180x180`, `favicon.ico`) estão em `public/`. Quando o logo
definitivo (`docs/design/logo.svg`) existir, copie-o para `public/logo.svg` e rode
`npm run generate-pwa-assets`.
