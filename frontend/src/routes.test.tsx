import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockBackendOffline, mockLogado, renderRoute } from './test/render';

describe('rotas', () => {
  it.each([
    ['/', 'Bem-vindo ao Goalfather'],
    ['/mercado', 'Mercado'],
    ['/escalacao', 'Escalação'],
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

  it('/login fica acessível mesmo com o backend fora do ar', async () => {
    mockBackendOffline();
    renderRoute('/login');
    expect(await screen.findByRole('heading', { level: 1, name: 'Entrar' })).toBeInTheDocument();
  });
});
