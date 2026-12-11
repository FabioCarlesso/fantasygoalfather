import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, mockLogado, renderRoute } from '../test/render';

describe('ApresentacaoPage', () => {
  it('/ sem login mostra a apresentação, não o formulário de login', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: true } } });
    renderRoute('/');

    expect(
      await screen.findByRole('heading', { level: 1, name: /Goalfather/ }),
    ).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Como funciona' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Senha')).not.toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'Entrar' })[0]).toHaveAttribute('href', '/login');
    expect((await screen.findAllByRole('link', { name: 'Entrar com Google' }))[0]).toHaveAttribute(
      'href',
      '/oauth2/authorization/google',
    );
    expect(screen.getByRole('link', { name: 'Política de privacidade' })).toHaveAttribute(
      'href',
      '/privacidade',
    );
    expect(screen.getByRole('link', { name: 'Ver o resumo das regras' })).toHaveAttribute(
      'href',
      '#regras',
    );
  });

  it('sem o login com Google, só mostra Entrar', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: false } } });
    renderRoute('/');

    expect(await screen.findByRole('heading', { name: 'Como funciona' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Entrar com Google' })).not.toBeInTheDocument();
  });

  it('/ com login vai direto para o jogo', async () => {
    mockLogado('USER');
    renderRoute('/');

    expect(await screen.findByRole('button', { name: 'Sair' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Como funciona' })).not.toBeInTheDocument();
  });

  it('outra tela sem login continua indo para o login', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: false } } });
    renderRoute('/liga');

    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
  });

  it('/sobre abre também para quem está logado', async () => {
    mockLogado('USER');
    renderRoute('/sobre');
    expect(await screen.findByRole('heading', { name: 'Como funciona' })).toBeInTheDocument();
  });

  it('o login tem o link para a apresentação', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: false } } });
    renderRoute('/login');
    expect(await screen.findByRole('link', { name: 'O que é o Goalfather' })).toHaveAttribute(
      'href',
      '/sobre',
    );
  });
});
