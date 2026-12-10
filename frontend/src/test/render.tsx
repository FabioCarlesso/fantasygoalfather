import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import type { ReactElement } from 'react';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { vi } from 'vitest';
import type { Papel, Usuario } from '../api/conta';
import { routes } from '../routes';

function testQueryClient() {
  return new QueryClient({ defaultOptions: { queries: { retry: false } } });
}

/** Renderiza a aplicação (rotas reais) começando em `path`. */
export function renderRoute(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  return render(
    <QueryClientProvider client={testQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

export function renderWithQuery(ui: ReactElement) {
  return render(<QueryClientProvider client={testQueryClient()}>{ui}</QueryClientProvider>);
}

/** Simula o backend fora do ar (fetch rejeita). */
export function mockBackendOffline() {
  const fetchMock = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

type RespostaMock = { status?: number; body?: unknown };

/**
 * Simula a API respondendo por caminho (ex.: `{ '/api/me': { body: usuario } }`) ou por método e
 * caminho (ex.: `{ 'POST /api/admin/usuarios': { status: 201, body } }`, que tem precedência).
 * Caminhos não listados respondem 404.
 */
export function mockApi(rotas: Record<string, RespostaMock>) {
  const fetchMock = vi.fn((...args: Parameters<typeof fetch>) => {
    const url = new URL(String(args[0]), 'http://localhost');
    const metodo = (args[1]?.method ?? 'GET').toUpperCase();
    const rota = rotas[`${metodo} ${url.pathname}`] ?? rotas[url.pathname];
    const status = rota ? (rota.status ?? 200) : 404;
    const corpo = status === 204 ? null : JSON.stringify(rota?.body ?? {});
    return Promise.resolve(
      new Response(corpo, { status, headers: { 'Content-Type': 'application/json' } }),
    );
  });
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}

export const USUARIO_TESTE: Usuario = {
  id: 1,
  nome: 'Jogador da Silva',
  login: 'jogador',
  email: 'jogador@goalfather.test',
  foto: null,
  papel: 'USER',
  temSenha: true,
};

/** Simula um usuário logado (`/api/me`) com o backend respondendo o resto como `rotas`. */
export function mockLogado(papel: Papel = 'USER', rotas: Record<string, RespostaMock> = {}) {
  return mockApi({
    '/api/me': { body: { ...USUARIO_TESTE, papel } },
    '/actuator/health': { body: { status: 'UP' } },
    ...rotas,
  });
}

export function mockFetchJson(body: unknown, status = 200) {
  const fetchMock = vi.fn().mockResolvedValue(
    new Response(JSON.stringify(body), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return fetchMock;
}
