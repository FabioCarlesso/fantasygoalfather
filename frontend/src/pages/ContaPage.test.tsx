import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { mockLogado, renderRoute, USUARIO_TESTE } from '../test/render';

describe('ContaPage', () => {
  it('mostra os dados e troca a senha pedindo a atual', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('USER', { '/api/me/senha': { status: 204 } });
    renderRoute('/conta');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Minha conta' }),
    ).toBeInTheDocument();
    expect(screen.getByText('jogador')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Administração' })).not.toBeInTheDocument();

    await user.type(screen.getByLabelText('Senha atual'), 'antiga-123');
    await user.type(screen.getByLabelText('Nova senha'), 'nova-senha-1');
    await user.type(screen.getByLabelText('Confirme a nova senha'), 'nova-senha-1');
    await user.click(screen.getByRole('button', { name: 'Salvar senha' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Senha salva.');
    const chamada = fetchMock.mock.calls.find(([url]) => String(url).endsWith('/api/me/senha'));
    expect(chamada?.[1]).toMatchObject({
      method: 'POST',
      body: JSON.stringify({ senhaAtual: 'antiga-123', novaSenha: 'nova-senha-1' }),
    });
  });

  it('quem só entra pelo Google cria a senha sem informar a atual', async () => {
    mockLogado('USER', { '/api/me': { body: { ...USUARIO_TESTE, temSenha: false } } });
    renderRoute('/conta');

    expect(await screen.findByRole('heading', { name: 'Criar senha' })).toBeInTheDocument();
    expect(screen.queryByLabelText('Senha atual')).not.toBeInTheDocument();
  });

  it('mostra o erro do backend', async () => {
    const user = userEvent.setup();
    mockLogado('USER', {
      '/api/me/senha': { status: 400, body: { detail: 'A senha atual não confere.' } },
    });
    renderRoute('/conta');

    await user.type(await screen.findByLabelText('Senha atual'), 'errada-123');
    await user.type(screen.getByLabelText('Nova senha'), 'nova-senha-1');
    await user.type(screen.getByLabelText('Confirme a nova senha'), 'nova-senha-1');
    await user.click(screen.getByRole('button', { name: 'Salvar senha' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('A senha atual não confere.');
  });

  it('ADMIN vê o atalho para a administração', async () => {
    mockLogado('ADMIN');
    renderRoute('/conta');

    expect(await screen.findByRole('link', { name: 'Administração' })).toHaveAttribute(
      'href',
      '/admin',
    );
  });
});
