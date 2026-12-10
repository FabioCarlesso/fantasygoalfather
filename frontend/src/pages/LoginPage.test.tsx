import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { mockApi, mockLogado, renderRoute, USUARIO_TESTE } from '../test/render';

const SEM_SESSAO = { '/api/me': { status: 401 } };

describe('LoginPage', () => {
  it('oferece o login com Google quando o backend tem o Google', async () => {
    mockApi({ ...SEM_SESSAO, '/api/auth/opcoes': { body: { google: true } } });
    renderRoute('/login');

    const botao = await screen.findByRole('link', { name: 'Entrar com Google' });
    expect(botao).toHaveAttribute('href', '/oauth2/authorization/google');
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('esconde o Google quando ele não está configurado', async () => {
    mockApi({ ...SEM_SESSAO, '/api/auth/opcoes': { body: { google: false } } });
    renderRoute('/login');

    expect(await screen.findByLabelText('Usuário ou e-mail')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Entrar com Google' })).not.toBeInTheDocument();
  });

  it('entra com usuário e senha e vai para o início', async () => {
    const user = userEvent.setup();
    const fetchMock = mockApi({
      ...SEM_SESSAO,
      '/api/auth/opcoes': { body: { google: false } },
      '/api/auth/login': { body: USUARIO_TESTE },
      '/actuator/health': { body: { status: 'UP' } },
    });
    renderRoute('/login');

    await user.type(await screen.findByLabelText('Usuário ou e-mail'), ' jogador ');
    await user.type(screen.getByLabelText('Senha'), 'senha-123');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Bem-vindo ao Goalfather' }),
    ).toBeInTheDocument();
    const chamada = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/api/auth/login'));
    expect(chamada?.[1]).toMatchObject({
      method: 'POST',
      body: JSON.stringify({ usuario: 'jogador', senha: 'senha-123' }),
    });
  });

  it('avisa quando usuário ou senha estão errados', async () => {
    const user = userEvent.setup();
    mockApi({ ...SEM_SESSAO, '/api/auth/login': { status: 401 } });
    renderRoute('/login');

    await user.type(await screen.findByLabelText('Usuário ou e-mail'), 'jogador');
    await user.type(screen.getByLabelText('Senha'), 'errada-123');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Usuário ou senha inválidos.');
  });

  it('mostra a mensagem do backend quando a conta está bloqueada', async () => {
    const user = userEvent.setup();
    mockApi({
      ...SEM_SESSAO,
      '/api/auth/login': {
        status: 429,
        body: { detail: 'Muitas tentativas com senha errada. Tente de novo em 15 minutos.' },
      },
    });
    renderRoute('/login');

    await user.type(await screen.findByLabelText('Usuário ou e-mail'), 'jogador');
    await user.type(screen.getByLabelText('Senha'), 'errada-123');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Muitas tentativas');
  });

  it('explica quando o e-mail do Google não está cadastrado', async () => {
    mockApi(SEM_SESSAO);
    renderRoute('/login?erro=nao-convidado');

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Seu e-mail do Google não está cadastrado na liga',
    );
  });

  it('explica quando a conta foi desativada', async () => {
    mockApi(SEM_SESSAO);
    renderRoute('/login?erro=desativado');

    expect(await screen.findByRole('alert')).toHaveTextContent('Sua conta está desativada');
  });

  it('mostra erro genérico para outras falhas do Google', async () => {
    mockApi(SEM_SESSAO);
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
