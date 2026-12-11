import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { mockApi, renderRoute } from '../test/render';

describe('PrivacidadePage', () => {
  it('abre sem login', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: true } } });
    renderRoute('/privacidade');

    expect(
      await screen.findByRole('heading', { name: 'Política de privacidade' }),
    ).toBeInTheDocument();
    expect(screen.getByText(/Não temos acesso a Gmail/)).toBeInTheDocument();
  });

  it('o login leva à política', async () => {
    mockApi({ '/api/me': { status: 401 }, '/api/auth/opcoes': { body: { google: true } } });
    renderRoute('/login');

    expect(await screen.findByRole('link', { name: 'Política de privacidade' })).toHaveAttribute(
      'href',
      '/privacidade',
    );
  });
});
