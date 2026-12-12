import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Destaques, Liga, LinhaRanking, Ranking } from '../api/ligas';
import type { Escalacao } from '../api/times';
import { mockLogado, renderRoute } from '../test/render';
import { mockViewport } from '../test/viewport';

const LIGA: Liga = {
  id: 7,
  nome: 'Garela',
  tipo: 'PONTOS_CORRIDOS',
  desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
  membros: 3,
};

function linha(dados: Partial<LinhaRanking>): LinhaRanking {
  return {
    usuarioId: 2,
    participante: 'Beto',
    timeId: 20,
    time: 'Furacão',
    eu: false,
    escalou: true,
    posicaoGeral: 1,
    variacaoGeral: 1,
    pontosGeral: 180.5,
    posicaoRodada: 2,
    variacaoRodada: 0,
    pontosRodada: 60,
    maiorPontuacao: 120.5,
    patrimonio: 110,
    ...dados,
  };
}

const RANKING: Ranking = {
  liga: LIGA,
  temporada: 2027,
  rodada: 2,
  rodadas: [1, 2],
  linhas: [
    linha({}),
    linha({
      usuarioId: 1,
      participante: 'Jogador da Silva',
      timeId: 10,
      time: 'Meu Time',
      eu: true,
      posicaoGeral: 2,
      variacaoGeral: -1,
      pontosGeral: 150,
      posicaoRodada: 1,
      pontosRodada: 76.21,
    }),
    linha({
      usuarioId: 3,
      participante: 'Novato',
      timeId: null,
      time: null,
      escalou: false,
      posicaoGeral: 3,
      variacaoGeral: 0,
      pontosGeral: 0,
      posicaoRodada: 3,
      pontosRodada: 0,
      maiorPontuacao: 0,
      patrimonio: null,
    }),
  ],
};

const DESTAQUES: Destaques = {
  temporada: 2027,
  rodada: 2,
  status: 'CONSOLIDADA',
  mito: {
    usuarioId: 1,
    participante: 'Jogador da Silva',
    timeId: 10,
    time: 'Meu Time',
    pontos: 76.21,
  },
  maiorPontuador: { atletaId: 5, apelido: 'Craque', posicao: 'ATA', clube: 'FLA', pontos: 21.3 },
  timesEscalados: 2,
  maisEscalados: [{ atletaId: 5, apelido: 'Craque', posicao: 'ATA', clube: 'FLA', times: 2 }],
};

const ROTAS = {
  '/api/ligas': { body: [LIGA] },
  '/api/ligas/7/ranking': { body: RANKING },
  '/api/ligas/7/destaques': { body: DESTAQUES },
};

const MERCADO = {
  temporada: 2027,
  rodada: 3,
  status: 'ABERTO',
  aberto: true,
  fechamentoMercado: null,
  fechamentoCalculado: false,
  agora: '2027-01-27T12:00:00Z',
};

describe('Início', () => {
  it('mostra a última pontuação, a posição, o mito e o top 3', async () => {
    mockLogado('USER', ROTAS);
    renderRoute('/');

    const situacao = await screen.findByRole('region', { name: 'Minha situação' });
    expect(within(situacao).getByText('76,21')).toBeInTheDocument();
    expect(within(situacao).getByText('2º lugar')).toBeInTheDocument();
    expect(within(situacao).getByText('de 3 · Geral 2027')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Mito da rodada 2' })).toBeInTheDocument();
    const top = screen.getByRole('list', { name: 'Três primeiros' });
    expect(
      within(top)
        .getAllByRole('listitem')
        .map((l) => l.textContent),
    ).toEqual(['1ºFuracão180,50', '2ºMeu Time150,00', '3ºNovato0,00']);
    expect(screen.getByRole('link', { name: 'Ver ranking' })).toHaveAttribute('href', '/liga');
  });

  it('sem liga, orienta a pedir o convite', async () => {
    mockLogado('USER', { '/api/ligas': { body: [] } });
    renderRoute('/');
    expect(
      await screen.findByRole('heading', { name: 'Você ainda não está em uma liga' }),
    ).toBeInTheDocument();
  });

  it('antes da primeira rodada, não inventa posição', async () => {
    mockLogado('USER', {
      ...ROTAS,
      '/api/ligas/7/ranking': { body: { ...RANKING, rodada: null, rodadas: [] } },
      '/api/ligas/7/destaques': {
        body: { ...DESTAQUES, rodada: null, mito: null, maiorPontuador: null, maisEscalados: [] },
      },
    });
    renderRoute('/');
    expect(await screen.findByText('Nenhuma rodada encerrada ainda')).toBeInTheDocument();
    expect(screen.queryByText('2º lugar')).not.toBeInTheDocument();
  });
});

describe('LigaPage', () => {
  it('no celular mostra a lista, destaca o meu time e troca para a rodada', async () => {
    mockViewport(360);
    const fetchMock = mockLogado('USER', ROTAS);
    const user = userEvent.setup();
    renderRoute('/liga');

    const lista = await screen.findByRole('list', { name: 'Classificação' });
    const itens = () =>
      within(screen.getByRole('list', { name: 'Classificação' })).getAllByRole('listitem');
    expect(within(lista).queryByRole('table')).not.toBeInTheDocument();
    expect(itens()[0]).toHaveTextContent('Furacão');
    expect(itens()[1]).toHaveAttribute('aria-current', 'true');
    expect(itens()[1]).toHaveTextContent('desceu 1');
    expect(itens()[2]).toHaveTextContent('Ainda sem time');
    expect(within(itens()[2]!).queryByRole('link')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Rodada' }));
    expect(itens()[0]).toHaveTextContent('Meu Time');
    expect(itens()[0]).toHaveTextContent('76,21');

    await user.selectOptions(screen.getByLabelText('Rodada'), '1');
    expect(
      fetchMock.mock.calls.some(([url]) => String(url).endsWith('/api/ligas/7/ranking?rodada=1')),
    ).toBe(true);
  });

  it('na web mostra a tabela e os destaques; o link de gestão é só do ADMIN', async () => {
    mockViewport(1366);
    mockLogado('ADMIN', ROTAS);
    renderRoute('/liga');

    const tabela = await screen.findByRole('table');
    expect(within(tabela).getByRole('columnheader', { name: 'Patrimônio' })).toBeInTheDocument();
    expect(within(tabela).getByRole('link', { name: 'Furacão' })).toHaveAttribute(
      'href',
      '/liga/times/20?rodada=2',
    );
    expect(await screen.findByText('Maior pontuador')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Gerenciar liga' })).toHaveAttribute(
      'href',
      '/liga/gestao',
    );
  });

  it('USER não vê o link de gestão nem abre a tela', async () => {
    mockLogado('USER', ROTAS);
    renderRoute('/liga');
    await screen.findByRole('list', { name: 'Classificação' });
    expect(screen.queryByRole('link', { name: 'Gerenciar liga' })).not.toBeInTheDocument();
  });

  it('mostra o erro com "Tentar de novo"', async () => {
    mockLogado('USER', { '/api/ligas': { status: 500 } });
    renderRoute('/liga');
    expect(await screen.findByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument();
  });
});

describe('TimePage', () => {
  const TIME = { id: 20, nome: 'Furacão', escudo: null, temporada: 2027, patrimonio: 110 };
  const ESCALACAO: Escalacao = {
    temporada: 2027,
    rodada: 2,
    statusRodada: 'CONSOLIDADA',
    mercadoAberto: false,
    time: { id: 20, nome: 'Furacão', escudo: null },
    esquema: '4-3-3',
    capitaoId: 5,
    copiada: false,
    atualizadaEm: null,
    patrimonio: 100,
    custo: 95,
    saldo: 5,
    pontos: 60,
    atletas: [
      {
        id: 5,
        apelido: 'Craque',
        posicao: 'ATA',
        clube: { id: 1, nome: 'Flamengo', abreviacao: 'FLA', escudoUrl: null },
        status: 'PROVAVEL',
        fotoUrl: null,
        precoCompra: 12,
        pontos: 10,
        capitao: true,
      },
    ],
    avisos: [],
    reservas: [],
  };
  const ROTAS_TIME = {
    '/api/times/20': { body: TIME },
    '/api/mercado/status': { body: MERCADO },
    '/api/regras': { body: { config: { multiplicadorCapitao: 1.5 }, scouts: [], esquemas: [] } },
    '/api/times/20/rodadas/2': { body: ESCALACAO },
    '/api/times/20/rodadas/3': { status: 403, body: { codigo: 'ESCALACAO_OCULTA' } },
  };

  it('com o mercado aberto começa pela última encerrada e esconde a atual', async () => {
    mockLogado('USER', ROTAS_TIME);
    const user = userEvent.setup();
    renderRoute('/liga/times/20');

    const lista = await screen.findByRole('list', { name: 'Escalação' });
    expect(screen.getByRole('heading', { level: 1, name: 'Furacão' })).toBeInTheDocument();
    // Pontos do capitão já multiplicados.
    expect(await within(lista).findByText('15,00')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Rodada'), '3');
    expect(await screen.findByText(/O mercado da rodada 3 está aberto/)).toBeInTheDocument();
    expect(screen.queryByText('Craque')).not.toBeInTheDocument();
  });

  it('time que não escalou aparece sem erro', async () => {
    mockLogado('USER', {
      ...ROTAS_TIME,
      '/api/times/20/rodadas/2': { body: { ...ESCALACAO, esquema: null, atletas: [], pontos: 0 } },
    });
    renderRoute('/liga/times/20?rodada=2');
    expect(await screen.findByText('Este time não escalou nesta rodada.')).toBeInTheDocument();
    expect(screen.getByText('0,00')).toBeInTheDocument();
  });
});

describe('convite da liga', () => {
  const CONVITE = { ligaId: 7, nome: 'Garela', membros: 3, jaSouMembro: false };

  it('entra na liga pelo link', async () => {
    const fetchMock = mockLogado('USER', {
      ...ROTAS,
      '/api/ligas/convites/abc': { body: CONVITE },
      'POST /api/ligas/convites/abc/entrar': { body: LIGA },
    });
    const user = userEvent.setup();
    renderRoute('/liga/convite/abc');
    await user.click(await screen.findByRole('button', { name: 'Entrar na liga' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Liga' })).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true);
  });

  it('avisa quando o link não vale mais', async () => {
    mockLogado();
    renderRoute('/liga/convite/velho');
    expect(await screen.findByRole('heading', { name: 'Convite inválido' })).toBeInTheDocument();
  });

  it('aberto sem login, volta ao convite depois de entrar com usuário e senha', async () => {
    const rotas = {
      '/api/auth/opcoes': { body: { google: false } },
      '/api/ligas/convites/abc': { body: CONVITE },
    };
    mockLogado('USER', { ...rotas, '/api/me': { status: 401 } });
    const user = userEvent.setup();
    renderRoute('/liga/convite/abc');
    await screen.findByRole('heading', { level: 1, name: 'Entrar' });

    const eu = { id: 1, nome: 'Eu', papel: 'USER', temSenha: true };
    mockLogado('USER', { ...rotas, 'POST /api/auth/login': { body: eu } });
    await user.type(screen.getByLabelText('Usuário ou e-mail'), 'eu');
    await user.type(screen.getByLabelText('Senha'), 'segredo123');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByRole('button', { name: 'Entrar na liga' })).toBeInTheDocument();
  });

  it('retoma o convite quando o login volta para o início (Google ou ativação)', async () => {
    const rotas = { ...ROTAS, '/api/ligas/convites/abc': { body: CONVITE } };
    mockLogado('USER', { ...rotas, '/api/me': { status: 401 } });
    const { unmount } = renderRoute('/liga/convite/abc');
    await screen.findByRole('heading', { level: 1, name: 'Entrar' });
    unmount();

    // O Google sai do app e volta para "/", já com a sessão.
    mockLogado('USER', rotas);
    const volta = renderRoute('/');
    expect(await screen.findByRole('button', { name: 'Entrar na liga' })).toBeInTheDocument();
    volta.unmount();

    // Uma vez só: depois disso o início abre normalmente.
    renderRoute('/');
    expect(await screen.findByText('2º lugar')).toBeInTheDocument();
  });
});

describe('GestaoLigaPage', () => {
  const ADMIN = { ...LIGA, conviteAtivo: true, conviteCriadoEm: '2027-01-20T12:00:00Z' };
  const MEMBROS = [
    { usuarioId: 1, nome: 'Jogador da Silva', timeId: 10, time: 'Meu Time', entrouEm: '' },
  ];

  it('cria a liga quando ainda não há nenhuma', async () => {
    const fetchMock = mockLogado('ADMIN', {
      'GET /api/admin/ligas': { body: [] },
      'POST /api/admin/ligas': { status: 201, body: ADMIN },
    });
    const user = userEvent.setup();
    renderRoute('/liga/gestao');
    await user.type(await screen.findByLabelText('Nome da liga'), 'Garela');
    await user.click(screen.getByRole('button', { name: 'Criar liga' }));
    const chamada = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(chamada?.[1]?.body).toBe(
      JSON.stringify({
        nome: 'Garela',
        desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
        premiacaoMensal: false,
      }),
    );
  });

  it('gera e revoga o link e remove um membro', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    const fetchMock = mockLogado('ADMIN', {
      '/api/admin/ligas': { body: [ADMIN] },
      '/api/admin/ligas/7/membros': { body: MEMBROS },
      '/api/admin/usuarios': { body: [] },
      'POST /api/admin/ligas/7/convite': { body: { url: 'https://g.test/liga/convite/xyz' } },
      'DELETE /api/admin/ligas/7/convite': { status: 204 },
      'DELETE /api/admin/ligas/7/membros/1': { status: 204 },
    });
    const user = userEvent.setup();
    renderRoute('/liga/gestao');

    await user.click(await screen.findByRole('button', { name: 'Gerar novo link' }));
    expect(await screen.findByLabelText('Link de convite')).toHaveValue(
      'https://g.test/liga/convite/xyz',
    );
    await user.click(screen.getByRole('button', { name: 'Revogar link' }));
    await user.click(await screen.findByRole('button', { name: 'Remover Jogador da Silva' }));
    const apagados = fetchMock.mock.calls
      .filter(([, init]) => init?.method === 'DELETE')
      .map(([url]) => String(url));
    expect(apagados).toEqual(['/api/admin/ligas/7/convite', '/api/admin/ligas/7/membros/1']);
  });

  it('USER não acessa', async () => {
    mockLogado('USER');
    renderRoute('/liga/gestao');
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Acesso restrito' }),
    ).toBeInTheDocument();
  });
});
