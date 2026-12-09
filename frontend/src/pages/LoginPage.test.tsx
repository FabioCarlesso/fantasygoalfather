import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, mockLogado, renderRoute } from '../test/render';

describe('LoginPage', () => {
  it('oferece o login com Google apontando para o backend', async () => {
    mockApi({ '/api/me': { status: 401 } });
    renderRoute('/login');

    const botao = await screen.findByRole('link', { name: 'Entrar com Google' });
    expect(botao).toHaveAttribute('href', '/oauth2/authorization/google');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('explica quando o e-mail não foi convidado', async () => {
    mockApi({ '/api/me': { status: 401 } });
    renderRoute('/login?erro=nao-convidado');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Seu e-mail não está na lista de convidados da liga',
    );
  });

  it('mostra erro genérico para outras falhas', async () => {
    mockApi({ '/api/me': { status: 401 } });
    renderRoute('/login?erro=qualquer');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível entrar com o Google',
    );
  });

  it('quem já está logado vai direto para o início', async () => {
    mockLogado();
    renderRoute('/login');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' }),
    ).toBeInTheDocument();
  });
});
