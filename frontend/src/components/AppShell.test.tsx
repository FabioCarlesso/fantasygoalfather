import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router';
import { beforeEach, describe, expect, it } from 'vitest';
import { rotasDoJogo, SEM_TIME } from '../test/jogo';
import { mockLogado, renderRoute, renderWithQuery } from '../test/render';
import { mockViewport } from '../test/viewport';
import { AppShell } from './AppShell';

const ITENS = ['Início', 'Mercado', 'Escalação', 'Parciais', 'Liga'];

function nav() {
  return screen.getByRole('navigation', { name: 'Navegação principal' });
}

function navLink(name: string) {
  return within(nav()).getByRole('link', { name });
}

describe('AppShell', () => {
  beforeEach(() => {
    mockLogado('USER', rotasDoJogo());
  });

  describe('celular (< 900 px)', () => {
    beforeEach(() => {
      mockViewport(390);
    });

    it('mostra cabeçalho com patrimônio e navegação inferior com 5 itens, sem barra lateral', async () => {
      renderRoute('/');
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });

      expect(document.querySelector('[data-layout]')).toHaveAttribute('data-layout', 'mobile');
      expect(screen.getByRole('banner', { name: 'Cabeçalho do app' })).toHaveTextContent(
        'Patrimônio',
      );
      await waitFor(() =>
        expect(screen.getByRole('banner', { name: 'Cabeçalho do app' })).toHaveTextContent(
          'C$ 100,00',
        ),
      );
      expect(screen.queryByRole('complementary')).not.toBeInTheDocument();
      expect(screen.getAllByRole('navigation', { name: 'Navegação principal' })).toHaveLength(1);
      expect(
        within(nav())
          .getAllByRole('link')
          .map((l) => l.textContent),
      ).toEqual(ITENS);
    });

    it('sem time, o cabeçalho mostra um traço no lugar do patrimônio', async () => {
      mockLogado('USER', { ...rotasDoJogo(), '/api/times/meu': SEM_TIME });
      renderRoute('/');
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });
      expect(screen.getByRole('banner', { name: 'Cabeçalho do app' })).toHaveTextContent(
        'Patrimônio–',
      );
    });

    it('tem um botão de tema compacto no cabeçalho', async () => {
      const user = userEvent.setup();
      renderRoute('/');
      const botao = await screen.findByRole('button', { name: /Tema do sistema/ });
      await user.click(botao);
      expect(document.documentElement).toHaveAttribute('data-theme', 'light');
    });
  });

  describe('web (≥ 900 px)', () => {
    beforeEach(() => {
      mockViewport(1366);
    });

    it('mostra a barra lateral com navegação, patrimônio, saldo e tema, sem navegação inferior', async () => {
      renderRoute('/mercado');
      await screen.findByRole('heading', { level: 1, name: 'Mercado' });

      expect(document.querySelector('[data-layout]')).toHaveAttribute('data-layout', 'web');
      const sidebar = screen.getByRole('complementary');
      expect(within(sidebar).getByRole('navigation', { name: 'Navegação principal' })).toBe(nav());
      expect(within(sidebar).getByText('Saldo')).toBeInTheDocument();
      await waitFor(() => expect(within(sidebar).getAllByText('C$ 100,00')).toHaveLength(2));
      expect(within(sidebar).getByRole('group', { name: 'Tema' })).toBeInTheDocument();
      expect(screen.queryByRole('banner', { name: 'Cabeçalho do app' })).not.toBeInTheDocument();
      expect(screen.getAllByRole('navigation', { name: 'Navegação principal' })).toHaveLength(1);
    });

    it('limita o conteúdo a 1180 px', async () => {
      renderRoute('/');
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });
      expect(screen.getByRole('main')).toHaveClass('max-w-[1180px]');
    });
  });

  it('troca de layout ao redimensionar, sem recarregar a página', async () => {
    const viewport = mockViewport(390);
    renderRoute('/liga');
    await screen.findByRole('heading', { level: 1, name: 'Liga' });
    expect(screen.queryByRole('complementary')).not.toBeInTheDocument();

    viewport.resize(1024);
    expect(screen.getByRole('complementary')).toBeInTheDocument();
    expect(navLink('Liga')).toHaveAttribute('aria-current', 'page');
    // O conteúdo da página continua montado.
    expect(screen.getByRole('heading', { level: 1, name: 'Liga' })).toBeInTheDocument();

    viewport.resize(899);
    expect(screen.queryByRole('complementary')).not.toBeInTheDocument();
    expect(navLink('Liga')).toHaveAttribute('aria-current', 'page');
  });

  it.each([
    [390, 'celular'],
    [1366, 'web'],
  ])(
    'em %i px (%s) marca o item ativo com aria-current e indicador além da cor',
    async (largura) => {
      mockViewport(largura);
      renderRoute('/parciais');
      await screen.findByRole('heading', { level: 1, name: 'Parciais' });

      expect(navLink('Parciais')).toHaveAttribute('aria-current', 'page');
      expect(navLink('Parciais')).toHaveClass('aria-[current=page]:font-bold');
      for (const name of ITENS.filter((n) => n !== 'Parciais')) {
        expect(navLink(name)).not.toHaveAttribute('aria-current');
      }
    },
  );

  it('encaixa o menu do usuário no cabeçalho (celular) e na barra lateral (web)', () => {
    const viewport = mockViewport(390);
    const router = createMemoryRouter(
      [
        {
          element: <AppShell userMenu={<button type="button">Menu do usuário</button>} />,
          children: [{ index: true, element: <p>conteúdo</p> }],
        },
      ],
      { initialEntries: ['/'] },
    );
    renderWithQuery(<RouterProvider router={router} />);

    expect(
      within(screen.getByRole('banner', { name: 'Cabeçalho do app' })).getByRole('button', {
        name: 'Menu do usuário',
      }),
    ).toBeInTheDocument();

    viewport.resize(1200);
    expect(
      within(screen.getByRole('complementary')).getByRole('button', { name: 'Menu do usuário' }),
    ).toBeInTheDocument();
  });
});
