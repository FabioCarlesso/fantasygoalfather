import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockBackendOffline, mockLogado, renderRoute } from './test/render';
import { mockViewport } from './test/viewport';

describe('rotas', () => {
  it.each([
    ['/', 'Bem-vindo ao Goalfather'],
    ['/mercado', 'Mercado'],
    ['/escalacao', 'Escalação'],
    ['/parciais', 'Parciais'],
    ['/liga', 'Liga'],
    ['/nao-existe', 'Página não encontrada'],
  ])('%s renderiza o título "%s" para quem está logado', async (path, title) => {
    mockLogado();
    renderRoute(path);
    expect(await screen.findByRole('heading', { level: 1, name: title })).toBeInTheDocument();
  });

  it('/admin abre para ADMIN', async () => {
    mockLogado('ADMIN');
    renderRoute('/admin');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Administração' }),
    ).toBeInTheDocument();
  });

  it('mostra o layout com marca e navegação inferior', async () => {
    mockLogado();
    renderRoute('/liga');
    expect(await screen.findByText('Goalfather')).toBeInTheDocument();
    expect(screen.getByText('O fantasy da Garela')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Navegação principal' })).toBeInTheDocument();
  });

  it('/login fica fora do shell (sem navegação nem patrimônio)', async () => {
    renderRoute('/login');
    await screen.findByRole('heading', { level: 1, name: 'Entrar' });
    expect(screen.getByText('Goalfather')).toBeInTheDocument();
    expect(
      screen.queryByRole('navigation', { name: 'Navegação principal' }),
    ).not.toBeInTheDocument();
    expect(screen.queryByText('Patrimônio')).not.toBeInTheDocument();
  });

  it('/login fica acessível mesmo com o backend fora do ar', async () => {
    mockBackendOffline();
    renderRoute('/login');
    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
  });

  it('mostra o usuário logado e o botão Sair no shell', async () => {
    mockViewport(1366);
    mockLogado();
    renderRoute('/');
    expect(await screen.findByText('Jogador da Silva')).toBeVisible();
    expect(screen.getByRole('button', { name: 'Sair' })).toBeInTheDocument();
  });

  it('manda para /login quem não está logado', async () => {
    mockLogado('USER', { '/api/me': { status: 401 } });
    renderRoute('/mercado');
    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
  });
});
