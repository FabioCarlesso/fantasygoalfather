import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import { mockApi, mockLogado, renderWithQuery, USUARIO_TESTE } from '../test/render';
import { UserMenu } from './UserMenu';

function renderMenu() {
  const router = createMemoryRouter(
    [
      { path: '/', element: <UserMenu /> },
      { path: '/login', element: <h1>Tela de login</h1> },
    ],
    { initialEntries: ['/'] },
  );
  return renderWithQuery(<RouterProvider router={router} />);
}

describe('UserMenu', () => {
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
  });

  it('mostra nome e iniciais quando não há foto', async () => {
    mockLogado();
    renderMenu();

    expect(await screen.findByText(USUARIO_TESTE.nome)).toBeInTheDocument();
    expect(screen.getByText('JS')).toBeInTheDocument();
  });

  it('mostra a foto quando o Google devolve uma', async () => {
    mockLogado('USER', {
      '/api/me': { body: { ...USUARIO_TESTE, foto: 'https://foto/jogador.png' } },
    });
    const { container } = renderMenu();

    await screen.findByText(USUARIO_TESTE.nome);
    expect(container.querySelector('img')).toHaveAttribute('src', 'https://foto/jogador.png');
  });

  it('não renderiza nada sem sessão', async () => {
    const fetchMock = mockApi({ '/api/me': { status: 401 } });
    const { container } = renderMenu();

    await waitFor(() => expect(fetchMock).toHaveBeenCalled());
    expect(container).toBeEmptyDOMElement();
  });

  it('"Sair" faz POST /logout com o token CSRF e vai para /login', async () => {
    const user = userEvent.setup();
    document.cookie = 'XSRF-TOKEN=token-123';
    const fetchMock = mockLogado('USER', { '/logout': { status: 204 } });
    renderMenu();

    await user.click(await screen.findByRole('button', { name: 'Sair' }));

    expect(await screen.findByRole('heading', { name: 'Tela de login' })).toBeInTheDocument();
    const chamada = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/logout'));
    expect(chamada?.[1]).toMatchObject({
      method: 'POST',
      headers: expect.objectContaining({ 'X-XSRF-TOKEN': 'token-123' }) as unknown,
    });
  });
});
