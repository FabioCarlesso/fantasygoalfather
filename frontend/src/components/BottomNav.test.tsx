import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import { mockLogado, renderRoute } from '../test/render';

function navLink(name: string) {
  const nav = screen.getByRole('navigation', { name: 'Navegação principal' });
  return within(nav).getByRole('link', { name });
}

describe('BottomNav', () => {
  beforeEach(() => {
    mockLogado();
  });

  it('marca apenas o item da rota atual como ativo', async () => {
    renderRoute('/mercado');
    await screen.findByRole('heading', { level: 1, name: 'Mercado' });

    expect(navLink('Mercado')).toHaveAttribute('aria-current', 'page');
    for (const name of ['Início', 'Escalação', 'Parciais', 'Liga']) {
      expect(navLink(name)).not.toHaveAttribute('aria-current');
    }
  });

  it('tem os 5 itens do protótipo, na ordem', async () => {
    renderRoute('/');
    await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });
    const nav = screen.getByRole('navigation', { name: 'Navegação principal' });
    expect(
      within(nav)
        .getAllByRole('link')
        .map((l) => l.textContent),
    ).toEqual(['Início', 'Mercado', 'Escalação', 'Parciais', 'Liga']);
  });

  it('"Início" só fica ativo na raiz', async () => {
    renderRoute('/');
    await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });
    expect(navLink('Início')).toHaveAttribute('aria-current', 'page');
    expect(navLink('Liga')).not.toHaveAttribute('aria-current');
  });

  it('navega e atualiza o item ativo ao clicar', async () => {
    const user = userEvent.setup();
    renderRoute('/');
    await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' });
    await user.click(navLink('Liga'));

    expect(await screen.findByRole('heading', { level: 1, name: 'Liga' })).toBeInTheDocument();
    expect(navLink('Liga')).toHaveAttribute('aria-current', 'page');
    expect(navLink('Início')).not.toHaveAttribute('aria-current');
  });
});
