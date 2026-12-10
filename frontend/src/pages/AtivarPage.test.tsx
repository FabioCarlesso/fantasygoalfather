import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { mockApi, renderRoute, USUARIO_TESTE } from '../test/render';

const LINK = { nome: 'Maria', login: 'maria', email: null, temSenha: false };

describe('AtivarPage', () => {
  it('mostra o usuário e cria a senha, já entrando no app', async () => {
    const user = userEvent.setup();
    const fetchMock = mockApi({
      '/api/me': { status: 401 },
      '/api/auth/ativacao': { body: LINK },
      '/api/auth/ativar': { body: { ...USUARIO_TESTE, nome: 'Maria' } },
      '/actuator/health': { body: { status: 'UP' } },
    });
    renderRoute('/ativar?token=abc');

    expect(await screen.findByRole('heading', { name: 'Criar senha' })).toBeInTheDocument();
    expect(screen.getByText('maria')).toBeInTheDocument();

    await user.type(screen.getByLabelText('Senha'), 'minha-senha');
    await user.type(screen.getByLabelText('Confirme a senha'), 'minha-senha');
    await user.click(screen.getByRole('button', { name: 'Salvar senha e entrar' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' }),
    ).toBeInTheDocument();
    const chamada = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/api/auth/ativar'));
    expect(chamada?.[1]).toMatchObject({
      method: 'POST',
      body: JSON.stringify({ token: 'abc', senha: 'minha-senha' }),
    });
  });

  it('confere a senha antes de enviar', async () => {
    const user = userEvent.setup();
    const fetchMock = mockApi({ '/api/auth/ativacao': { body: LINK } });
    renderRoute('/ativar?token=abc');

    await user.type(await screen.findByLabelText('Senha'), 'curta');
    await user.click(screen.getByRole('button', { name: 'Salvar senha e entrar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('pelo menos 8 caracteres');

    await user.clear(screen.getByLabelText('Senha'));
    await user.type(screen.getByLabelText('Senha'), 'minha-senha');
    await user.type(screen.getByLabelText('Confirme a senha'), 'outra-senha');
    await user.click(screen.getByRole('button', { name: 'Salvar senha e entrar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('As senhas não conferem.');

    expect(fetchMock.mock.calls.some(([url]) => String(url).endsWith('/api/auth/ativar'))).toBe(
      false,
    );
  });

  it('avisa quando o link não vale mais', async () => {
    mockApi({ '/api/auth/ativacao': { status: 404 } });
    renderRoute('/ativar?token=velho');

    expect(await screen.findByRole('heading', { name: 'Link inválido' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Ir para o login' })).toHaveAttribute('href', '/login');
  });

  it('sem token, o link é inválido', async () => {
    mockApi({});
    renderRoute('/ativar');

    expect(await screen.findByRole('heading', { name: 'Link inválido' })).toBeInTheDocument();
  });
});
