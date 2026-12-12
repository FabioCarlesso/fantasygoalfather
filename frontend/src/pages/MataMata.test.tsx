import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { LadoMataMata, Liga, LigaAdmin, MataMata } from '../api/ligas';
import { mockLogado, renderRoute } from '../test/render';
import { mockViewport } from '../test/viewport';

const MATA: Liga = {
  id: 9,
  nome: 'Copa Garela',
  tipo: 'MATA_MATA',
  desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
  membros: 4,
  mataMata: {
    vagas: 4,
    rodadaInicial: 5,
    chaveamento: 'ALEATORIO',
    desempate: ['PONTOS_TEMPORADA', 'PATRIMONIO'],
    sorteado: true,
  },
};

function lado(usuarioId: number, time: string, dados: Partial<LadoMataMata> = {}): LadoMataMata {
  return {
    usuarioId,
    participante: `Dono do ${time}`,
    timeId: usuarioId * 10,
    time,
    semente: usuarioId,
    pontos: null,
    escalou: false,
    eu: false,
    ...dados,
  };
}

const CHAVE: MataMata = {
  liga: MATA,
  temporada: 2027,
  sorteado: true,
  inscritos: [],
  fases: [
    {
      numero: 1,
      rodada: 5,
      status: 'CONSOLIDADA',
      confrontos: [
        {
          numero: 1,
          a: lado(1, 'Alfa', { pontos: 50, escalou: true, eu: true }),
          b: lado(4, 'Delta', { pontos: 0, escalou: false }),
          vencedor: 1,
          motivo: 'NAO_ESCALOU',
          criterio: null,
        },
        {
          numero: 2,
          a: lado(2, 'Beta', { pontos: 30, escalou: true }),
          b: lado(3, 'Gama', { pontos: 30, escalou: true }),
          vencedor: 3,
          motivo: 'DESEMPATE',
          criterio: 'PATRIMONIO',
        },
      ],
    },
    {
      numero: 2,
      rodada: 6,
      status: 'ABERTO',
      confrontos: [
        {
          numero: 1,
          a: lado(1, 'Alfa', { eu: true }),
          b: lado(3, 'Gama'),
          vencedor: null,
          motivo: null,
          criterio: null,
        },
      ],
    },
  ],
  campeao: null,
};

describe('mata-mata na tela da liga', () => {
  it('mostra as fases com quem passou e por quê', async () => {
    mockViewport(360);
    mockLogado('USER', {
      '/api/ligas': { body: [MATA] },
      '/api/ligas/9/mata-mata': { body: CHAVE },
    });
    renderRoute('/liga');

    const semi = await screen.findByRole('region', {
      name: 'Semifinal · rodada 5 · encerrada',
    });
    const alfaDelta = within(semi).getByRole('listitem', { name: 'Alfa x Delta' });
    expect(alfaDelta).toHaveTextContent('Alfa (você)');
    expect(alfaDelta).toHaveTextContent('Não escalou');
    expect(alfaDelta).toHaveTextContent('Passou porque o adversário não escalou.');
    expect(within(alfaDelta).getAllByLabelText('Passou')).toHaveLength(1);
    expect(within(semi).getByRole('listitem', { name: 'Beta x Gama' })).toHaveTextContent(
      'Empate: passou no desempate por patrimônio.',
    );

    const final = screen.getByRole('region', { name: 'Final · rodada 6 · a jogar' });
    expect(within(final).queryByLabelText('Passou')).not.toBeInTheDocument();
    expect(within(final).getAllByText('–')).toHaveLength(2);
    // Não é pontos corridos: nada de classificação.
    expect(screen.queryByRole('list', { name: 'Classificação' })).not.toBeInTheDocument();
  });

  it('mostra o campeão', async () => {
    mockLogado('USER', {
      '/api/ligas': { body: [MATA] },
      '/api/ligas/9/mata-mata': { body: { ...CHAVE, campeao: lado(3, 'Gama') } },
    });
    renderRoute('/liga');
    expect(await screen.findByText('Campeão: Gama')).toBeInTheDocument();
  });

  it('antes do sorteio mostra os inscritos e as vagas', async () => {
    const aberto = { ...MATA, membros: 2, mataMata: { ...MATA.mataMata!, sorteado: false } };
    mockLogado('USER', {
      '/api/ligas': { body: [aberto] },
      '/api/ligas/9/mata-mata': {
        body: {
          ...CHAVE,
          liga: aberto,
          sorteado: false,
          fases: [],
          inscritos: [
            { usuarioId: 1, participante: 'Ana', time: 'Alfa', eu: true },
            { usuarioId: 2, participante: 'Beto', time: null, eu: false },
          ],
        },
      },
    });
    renderRoute('/liga');
    expect(await screen.findByRole('heading', { name: 'Inscritos (2 de 4)' })).toBeInTheDocument();
    const inscritos = within(screen.getByRole('list', { name: 'Inscritos' })).getAllByRole(
      'listitem',
    );
    expect(inscritos.map((i) => i.textContent)).toEqual(['1Alfa (você)Ana', '2BetoBeto']);
    expect(screen.getByText(/A 1ª fase é a rodada 5/)).toBeInTheDocument();
  });
});

describe('convite do mata-mata', () => {
  it('com as vagas preenchidas não oferece entrar', async () => {
    mockLogado('USER', {
      '/api/ligas/convites/abc': {
        body: {
          ligaId: 9,
          nome: 'Copa',
          tipo: 'MATA_MATA',
          membros: 4,
          vagas: 4,
          jaSouMembro: false,
        },
      },
    });
    renderRoute('/liga/convite/abc');
    expect(await screen.findByText('As vagas já foram preenchidas.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Entrar na liga' })).not.toBeInTheDocument();
  });

  it('com vaga, diz quantas faltam', async () => {
    mockLogado('USER', {
      '/api/ligas/convites/abc': {
        body: {
          ligaId: 9,
          nome: 'Copa',
          tipo: 'MATA_MATA',
          membros: 3,
          vagas: 4,
          jaSouMembro: false,
        },
      },
    });
    renderRoute('/liga/convite/abc');
    expect(await screen.findByText(/3 de 4 vagas preenchidas/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Entrar na liga' })).toBeEnabled();
  });
});

describe('gestão do mata-mata', () => {
  const ADMIN: LigaAdmin = { ...MATA, conviteAtivo: false, conviteCriadoEm: null };

  function enviados(fetchMock: ReturnType<typeof mockLogado>, metodo: string, url: string) {
    return fetchMock.mock.calls
      .filter(([u, init]) => init?.method === metodo && String(u) === url)
      .map(([, init]) => (init?.body ? JSON.parse(String(init.body)) : null));
  }

  it('cria o mata-mata com vagas, rodada inicial e chaveamento', async () => {
    const fetchMock = mockLogado('ADMIN', {
      'GET /api/admin/ligas': { body: [] },
      'POST /api/admin/ligas': { status: 201, body: ADMIN },
    });
    const user = userEvent.setup();
    renderRoute('/liga/gestao');

    await user.click(await screen.findByText('Criar mata-mata', { selector: 'summary' }));
    await user.type(screen.getByLabelText('Nome do mata-mata'), 'Copa Garela');
    await user.selectOptions(screen.getByLabelText('Vagas'), '16');
    const rodada = screen.getByLabelText('Rodada inicial');
    await user.clear(rodada);
    await user.type(rodada, '36');
    // 16 vagas são 4 fases: a rodada inicial vai até a 35.
    expect(screen.getByText('De 1 a 35, para a final caber na temporada.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Criar mata-mata' })).toBeDisabled();
    await user.clear(rodada);
    await user.type(rodada, '20');
    expect(screen.getByText('Fases nas rodadas 20 a 23, uma por rodada.')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Chaveamento'), 'RANKING');
    await user.click(screen.getByRole('button', { name: 'Criar mata-mata' }));

    expect(await screen.findByText(/Mata-mata criado/)).toBeInTheDocument();
    expect(enviados(fetchMock, 'POST', '/api/admin/ligas')).toEqual([
      {
        nome: 'Copa Garela',
        desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
        tipo: 'MATA_MATA',
        vagas: 16,
        rodadaInicial: 20,
        chaveamento: 'RANKING',
        desempateMataMata: ['PONTOS_TEMPORADA', 'PATRIMONIO'],
      },
    ]);
  });

  it('só sorteia com as vagas preenchidas e depois de confirmar', async () => {
    const naoSorteado = { ...ADMIN, mataMata: { ...ADMIN.mataMata!, sorteado: false } };
    const membros = [1, 2, 3, 4].map((id) => ({
      usuarioId: id,
      nome: `Jogador ${id}`,
      timeId: id * 10,
      time: `Time ${id}`,
      entrouEm: '',
    }));
    const fetchMock = mockLogado('ADMIN', {
      '/api/admin/ligas': { body: [naoSorteado] },
      '/api/admin/ligas/9/membros': { body: membros },
      '/api/admin/usuarios': { body: [{ id: 5, nome: 'Quinto', situacao: 'ATIVO' }] },
      'POST /api/admin/ligas/9/mata-mata/sorteio': { body: CHAVE },
    });
    const user = userEvent.setup();
    renderRoute('/liga/gestao');

    expect(await screen.findByRole('heading', { name: 'Membros (4 de 4)' })).toBeInTheDocument();
    // Cheio: não dá para incluir mais ninguém.
    expect(screen.queryByLabelText('Incluir participante')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Sortear a chave' }));
    const dialogo = screen.getByRole('alertdialog', { name: 'Sortear a chave?' });
    expect(enviados(fetchMock, 'POST', '/api/admin/ligas/9/mata-mata/sorteio')).toHaveLength(0);
    await user.click(within(dialogo).getByRole('button', { name: 'Sortear' }));
    expect(enviados(fetchMock, 'POST', '/api/admin/ligas/9/mata-mata/sorteio')).toHaveLength(1);
  });

  it('com vagas faltando, não sorteia; sorteado, trava as opções e os membros', async () => {
    const faltando = {
      ...ADMIN,
      membros: 3,
      mataMata: { ...ADMIN.mataMata!, sorteado: false },
    };
    mockLogado('ADMIN', {
      '/api/admin/ligas': { body: [faltando] },
      '/api/admin/ligas/9/membros': { body: [] },
      '/api/admin/usuarios': { body: [] },
    });
    const { unmount } = renderRoute('/liga/gestao');
    expect(await screen.findByText(/Faltam 1 de 4 vagas/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sortear a chave' })).toBeDisabled();
    unmount();

    mockLogado('ADMIN', {
      '/api/admin/ligas': { body: [ADMIN] },
      '/api/admin/ligas/9/membros': {
        body: [{ usuarioId: 1, nome: 'Jogador 1', timeId: 10, time: 'Time 1', entrouEm: '' }],
      },
      '/api/admin/usuarios': { body: [] },
    });
    renderRoute('/liga/gestao');
    expect(await screen.findByText(/Chave sorteada/)).toBeInTheDocument();
    // O formulário da liga (o de criar outro mata-mata fica fechado, mais abaixo).
    const painel = within(screen.getByRole('region', { name: 'Liga Copa Garela' }));
    expect(painel.queryByRole('button', { name: 'Sortear a chave' })).not.toBeInTheDocument();
    expect(painel.getByLabelText('Vagas')).toBeDisabled();
    expect(painel.getByLabelText('Rodada inicial')).toBeDisabled();
    expect(painel.getByLabelText('Nome do mata-mata')).toBeEnabled();
    expect(await painel.findByRole('button', { name: 'Remover Jogador 1' })).toBeDisabled();
  });
});
