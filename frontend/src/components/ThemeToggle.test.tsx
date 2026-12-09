import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { THEME_STORAGE_KEY } from '../theme/theme';
import { ThemeToggle } from './ThemeToggle';

const html = document.documentElement;

describe('ThemeToggle', () => {
  it('começa em "sistema" sem data-theme', () => {
    render(<ThemeToggle />);
    expect(screen.getByRole('button', { name: 'Tema do sistema' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    expect(html).not.toHaveAttribute('data-theme');
  });

  it('aplica e persiste o tema escuro e o claro', async () => {
    const user = userEvent.setup();
    render(<ThemeToggle />);

    await user.click(screen.getByRole('button', { name: 'Tema escuro' }));
    expect(html).toHaveAttribute('data-theme', 'dark');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('dark');
    expect(screen.getByRole('button', { name: 'Tema escuro' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );

    await user.click(screen.getByRole('button', { name: 'Tema claro' }));
    expect(html).toHaveAttribute('data-theme', 'light');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
  });

  it('restaura a escolha salva ao montar de novo', async () => {
    const user = userEvent.setup();
    const { unmount } = render(<ThemeToggle />);
    await user.click(screen.getByRole('button', { name: 'Tema escuro' }));
    unmount();

    render(<ThemeToggle />);
    expect(screen.getByRole('button', { name: 'Tema escuro' })).toHaveAttribute(
      'aria-pressed',
      'true',
    );
  });

  it('"sistema" remove data-theme e a preferência salva', async () => {
    const user = userEvent.setup();
    render(<ThemeToggle />);
    await user.click(screen.getByRole('button', { name: 'Tema escuro' }));
    await user.click(screen.getByRole('button', { name: 'Tema do sistema' }));

    expect(html).not.toHaveAttribute('data-theme');
    expect(localStorage.getItem(THEME_STORAGE_KEY)).toBeNull();
  });

  it('versão compacta alterna claro → escuro → sistema em um único botão', async () => {
    const user = userEvent.setup();
    render(<ThemeToggle compact />);

    await user.click(screen.getByRole('button', { name: /^Tema do sistema/ }));
    expect(html).toHaveAttribute('data-theme', 'light');
    await user.click(screen.getByRole('button', { name: /^Tema claro/ }));
    expect(html).toHaveAttribute('data-theme', 'dark');
    await user.click(screen.getByRole('button', { name: /^Tema escuro/ }));
    expect(html).not.toHaveAttribute('data-theme');
    expect(screen.getAllByRole('button')).toHaveLength(1);
  });
});
