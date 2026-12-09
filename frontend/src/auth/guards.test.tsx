import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { mockApi, mockBackendOffline, mockLogado, renderRoute } from '../test/render';

describe('RequireAuth', () => {
  it('manda para /login quem não está logado', async () => {
    mockApi({ '/api/me': { status: 401 } });
    renderRoute('/mercado');

    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Mercado' })).not.toBeInTheDocument();
  });

  it('mostra erro com "Tentar de novo" se o backend está fora do ar', async () => {
    mockBackendOffline();
    renderRoute('/liga');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível falar com o servidor.',
    );
    expect(screen.getByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument();
  });

  it('recupera quando o backend volta e o usuário tenta de novo', async () => {
    const user = userEvent.setup();
    mockBackendOffline();
    renderRoute('/liga');
    await screen.findByRole('alert');

    mockLogado();
    await user.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('heading', { level: 1, name: 'Liga' })).toBeInTheDocument();
  });
});

describe('RequireAdmin', () => {
  it('bloqueia /admin para USER', async () => {
    mockLogado('USER');
    renderRoute('/admin');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Acesso restrito' }),
    ).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Administração' })).not.toBeInTheDocument();
  });

  it('manda para /login quem não está logado', async () => {
    mockApi({ '/api/me': { status: 401 } });
    renderRoute('/admin');

    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
  });
});
