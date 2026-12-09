import { screen } from '@testing-library/react';
import { beforeEach, describe, expect, it } from 'vitest';
import { mockBackendOffline, renderRoute } from './test/render';

describe('rotas', () => {
  beforeEach(() => {
    mockBackendOffline();
  });

  it.each([
    ['/', 'Bem-vindo ao Goalfather'],
    ['/mercado', 'Mercado'],
    ['/escalacao', 'Escalação'],
    ['/liga', 'Liga'],
    ['/admin', 'Administração'],
    ['/login', 'Entrar'],
    ['/nao-existe', 'Página não encontrada'],
  ])('%s renderiza o título "%s"', async (path, title) => {
    renderRoute(path);
    expect(await screen.findByRole('heading', { level: 1, name: title })).toBeInTheDocument();
  });

  it('mostra o layout com marca e navegação inferior', async () => {
    renderRoute('/liga');
    expect(await screen.findByText('Goalfather')).toBeInTheDocument();
    expect(screen.getByText('O fantasy da Garela')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Navegação principal' })).toBeInTheDocument();
  });
});
