import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { UsuarioAdmin } from '../api/usuarios';
import { mockLogado, renderRoute, USUARIO_TESTE } from '../test/render';

function participante(dados: Partial<UsuarioAdmin>): UsuarioAdmin {
  return {
    id: 10,
    nome: 'Zé',
    login: 'ze',
    email: null,
    foto: null,
    papel: 'USER',
    situacao: 'ATIVO',
    temSenha: true,
    ultimoAcesso: '2026-12-10T12:00:00Z',
    criadoEm: '2026-12-01T12:00:00Z',
    ...dados,
  };
}

const EU = participante({ id: USUARIO_TESTE.id, nome: 'Eu Mesmo', login: 'eu', papel: 'ADMIN' });
const LINK = { url: 'https://goalfather.test/ativar?token=xyz', expiraEm: '2026-12-17T12:00:00Z' };

describe('UsuariosAdminPage', () => {
  afterEach(() => vi.restoreAllMocks());

  it('lista os participantes com papel e situação, sem "Desativar" para si mesmo', async () => {
    mockLogado('ADMIN', {
      '/api/admin/usuarios': {
        body: [EU, participante({ situacao: 'AGUARDANDO_ATIVACAO', ultimoAcesso: null })],
      },
    });
    renderRoute('/admin/usuarios');

    const ze = await screen.findByRole('article', { name: 'Zé' });
    expect(within(ze).getByText('Aguardando ativação')).toBeInTheDocument();
    expect(within(ze).getByText('Último acesso: nunca')).toBeInTheDocument();
    expect(within(ze).getByRole('button', { name: 'Desativar' })).toBeInTheDocument();

    const eu = screen.getByRole('article', { name: 'Eu Mesmo' });
    expect(within(eu).getByText('Administrador')).toBeInTheDocument();
    expect(within(eu).queryByRole('button', { name: 'Desativar' })).not.toBeInTheDocument();
  });

  it('cadastra um participante e mostra o link para mandar no WhatsApp', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', {
      'GET /api/admin/usuarios': { body: [EU] },
      'POST /api/admin/usuarios': {
        status: 201,
        body: { usuario: participante({ nome: 'Maria', login: 'maria' }), link: LINK },
      },
    });
    renderRoute('/admin/usuarios');

    await user.click(await screen.findByRole('button', { name: 'Novo participante' }));
    await user.type(screen.getByLabelText('Nome'), 'Maria');
    await user.type(screen.getByLabelText('Usuário'), 'Maria');
    await user.click(screen.getByRole('button', { name: 'Cadastrar e gerar link' }));

    expect(
      await screen.findByRole('heading', { name: 'Link de acesso de Maria' }),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Link de acesso')).toHaveValue(LINK.url);
    const whatsapp = screen.getByRole('link', { name: 'Enviar no WhatsApp' });
    expect(whatsapp.getAttribute('href')).toContain('https://wa.me/?text=');
    expect(decodeURIComponent(whatsapp.getAttribute('href') ?? '')).toContain(LINK.url);

    const chamada = fetchMock.mock.calls.find(
      ([url, init]) => String(url).endsWith('/api/admin/usuarios') && init?.method === 'POST',
    );
    expect(chamada?.[1]?.body).toBe(
      JSON.stringify({ nome: 'Maria', login: 'maria', email: '', papel: 'USER' }),
    );
  });

  it('mostra o erro do backend ao cadastrar', async () => {
    const user = userEvent.setup();
    mockLogado('ADMIN', {
      'GET /api/admin/usuarios': { body: [EU] },
      'POST /api/admin/usuarios': {
        status: 409,
        body: { detail: 'Já existe um participante com este usuário.' },
      },
    });
    renderRoute('/admin/usuarios');

    await user.click(await screen.findByRole('button', { name: 'Novo participante' }));
    await user.type(screen.getByLabelText('Nome'), 'Outro');
    await user.type(screen.getByLabelText('Usuário'), 'eu');
    await user.click(screen.getByRole('button', { name: 'Cadastrar e gerar link' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe um participante com este usuário.',
    );
  });

  it('desativa depois de confirmar e gera link novo', async () => {
    const user = userEvent.setup();
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const ze = participante({});
    const fetchMock = mockLogado('ADMIN', {
      '/api/admin/usuarios': { body: [EU, ze] },
      '/api/admin/usuarios/10/desativar': { body: { ...ze, situacao: 'DESATIVADO' } },
      '/api/admin/usuarios/10/link': { body: { usuario: ze, link: LINK } },
    });
    renderRoute('/admin/usuarios');

    const card = await screen.findByRole('article', { name: 'Zé' });
    await user.click(within(card).getByRole('button', { name: 'Gerar link de nova senha' }));
    expect(
      await screen.findByRole('heading', { name: 'Link de acesso de Zé' }),
    ).toBeInTheDocument();

    await user.click(within(card).getByRole('button', { name: 'Desativar' }));
    expect(window.confirm).toHaveBeenCalled();
    expect(
      fetchMock.mock.calls.some(([url]) =>
        String(url).endsWith('/api/admin/usuarios/10/desativar'),
      ),
    ).toBe(true);
  });

  it('USER não acessa', async () => {
    mockLogado('USER');
    renderRoute('/admin/usuarios');

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Acesso restrito' }),
    ).toBeInTheDocument();
  });
});
