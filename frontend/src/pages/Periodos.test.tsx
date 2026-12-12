import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Liga, LigaAdmin, Periodo, Ranking } from '../api/ligas';
import { mockLogado, renderRoute } from '../test/render';
import { mockViewport } from '../test/viewport';

const LIGA: Liga = {
  id: 7,
  nome: 'Garela',
  tipo: 'PONTOS_CORRIDOS',
  desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
  membros: 3,
  premiacaoMensal: true,
};

const podio = (pontos: [number, number, number]) => [
  {
    posicao: 1,
    usuarioId: 1,
    participante: 'Ana',
    timeId: 10,
    time: 'Furacão',
    pontos: pontos[0],
    eu: false,
  },
  {
    posicao: 2,
    usuarioId: 2,
    participante: 'Jogador',
    timeId: 20,
    time: 'Meu Time',
    pontos: pontos[1],
    eu: true,
  },
  {
    posicao: 3,
    usuarioId: 3,
    participante: 'Beto',
    timeId: 30,
    time: null,
    pontos: pontos[2],
    eu: false,
  },
];

const PERIODOS: Periodo[] = [
  {
    tipo: 'TURNO',
    codigo: 'TURNO-1',
    nome: '1º turno',
    rodadas: Array.from({ length: 19 }, (_, i) => i + 1),
    encerradas: 6,
    status: 'EM_ANDAMENTO',
    podio: podio([350, 320.5, 300]),
  },
  {
    tipo: 'TURNO',
    codigo: 'TURNO-2',
    nome: '2º turno',
    rodadas: Array.from({ length: 19 }, (_, i) => i + 20),
    encerradas: 0,
    status: 'FUTURO',
    podio: [],
  },
  {
    tipo: 'MES',
    codigo: 'MES-2027-04',
    nome: 'Abril',
    rodadas: [1, 2, 3, 4],
    encerradas: 4,
    status: 'ENCERRADO',
    podio: podio([240, 230, 200]),
  },
  {
    tipo: 'MES',
    codigo: 'MES-2027-05',
    nome: 'Maio',
    rodadas: [5, 6, 7, 8],
    encerradas: 2,
    status: 'EM_ANDAMENTO',
    podio: podio([120, 110, 90]),
  },
];

const RANKING: Ranking = {
  liga: LIGA,
  temporada: 2027,
  rodada: 6,
  rodadas: [1, 2, 3, 4, 5, 6],
  linhas: [
    {
      usuarioId: 1,
      participante: 'Ana',
      timeId: 10,
      time: 'Furacão',
      eu: false,
      escalou: true,
      posicaoGeral: 1,
      variacaoGeral: 0,
      pontosGeral: 350,
      posicaoRodada: 1,
      variacaoRodada: 0,
      pontosRodada: 60,
      maiorPontuacao: 90,
      patrimonio: 110,
    },
  ],
};

const ROTAS = {
  '/api/ligas': { body: [LIGA] },
  '/api/ligas/7/ranking': { body: RANKING },
  '/api/ligas/7/destaques': {
    body: {
      temporada: 2027,
      rodada: null,
      status: null,
      mito: null,
      maiorPontuador: null,
      timesEscalados: 0,
      maisEscalados: [],
    },
  },
  '/api/ligas/7/periodos': { body: PERIODOS },
};

const textos = (lista: HTMLElement) =>
  within(lista)
    .getAllByRole('listitem')
    .map((l) => l.textContent);

describe('premiação por turno e mês', () => {
  it('na aba Turno mostra o turno em andamento, o pódio parcial e o ranking do período', async () => {
    mockViewport(1366);
    const fetchMock = mockLogado('USER', ROTAS);
    const user = userEvent.setup();
    renderRoute('/liga');

    await user.click(await screen.findByRole('button', { name: 'Turno' }));
    const situacao = await screen.findByRole('region', { name: 'Situação · 1º turno' });
    expect(situacao).toHaveTextContent('Rodadas 1 a 19');
    expect(situacao).toHaveTextContent('6 de 19 rodadas encerradas');
    expect(situacao).toHaveTextContent('Pódio parcial');
    expect(textos(within(situacao).getByRole('list', { name: 'Pódio · 1º turno' }))).toEqual([
      '1ºFuracãoAna350,00',
      '2ºMeu Time (você)Jogador320,50',
      '3ºBeto300,00',
    ]);
    expect(
      fetchMock.mock.calls.some(([url]) =>
        String(url).endsWith('/api/ligas/7/ranking?periodo=TURNO-1'),
      ),
    ).toBe(true);
    // Na web, a coluna do total leva o nome do turno.
    expect(await screen.findByRole('columnheader', { name: '1º turno' })).toBeInTheDocument();
    expect(screen.getByText(/Nenhum turno terminou ainda/)).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Turno'), 'TURNO-2');
    const futuro = await screen.findByRole('region', { name: 'Situação · 2º turno' });
    expect(futuro).toHaveTextContent('Ainda não começou');
    expect(futuro).toHaveTextContent('Começa na rodada 20');
  });

  it('na aba Mês abre o mês em andamento e lista os vencedores dos que acabaram', async () => {
    mockViewport(360);
    mockLogado('USER', ROTAS);
    const user = userEvent.setup();
    renderRoute('/liga');

    expect(await screen.findByRole('button', { name: 'Geral' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Mês' }));
    expect(await screen.findByRole('region', { name: 'Situação · Maio' })).toHaveTextContent(
      '2 de 4 rodadas encerradas',
    );
    const vencedores = screen.getByRole('list', { name: 'Pódio · Abril' });
    expect(textos(vencedores)[0]).toBe('1ºFuracãoAna240,00');
  });

  it('sem a premiação mensal não há aba Mês', async () => {
    mockLogado('USER', { ...ROTAS, '/api/ligas': { body: [{ ...LIGA, premiacaoMensal: false }] } });
    renderRoute('/liga');
    expect(await screen.findByRole('button', { name: 'Turno' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Geral 2027' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Mês' })).not.toBeInTheDocument();
  });

  it('o ADMIN liga a premiação mensal na liga', async () => {
    const admin: LigaAdmin = {
      ...LIGA,
      premiacaoMensal: false,
      conviteAtivo: false,
      conviteCriadoEm: null,
    };
    const fetchMock = mockLogado('ADMIN', {
      'GET /api/admin/ligas': { body: [admin] },
      '/api/admin/ligas/7/membros': { body: [] },
      'PUT /api/admin/ligas/7': { body: { ...admin, premiacaoMensal: true } },
    });
    const user = userEvent.setup();
    renderRoute('/liga/gestao');

    const painel = await screen.findByRole('region', { name: 'Liga Garela' });
    const caixa = within(painel).getByRole('checkbox', { name: /Premiação mensal/ });
    expect(caixa).not.toBeChecked();
    await user.click(caixa);
    await user.click(within(painel).getByRole('button', { name: 'Salvar' }));

    expect(await screen.findByText('Liga salva.')).toBeInTheDocument();
    const corpo = fetchMock.mock.calls.find(
      ([u, init]) => init?.method === 'PUT' && String(u) === '/api/admin/ligas/7',
    )?.[1]?.body;
    expect(JSON.parse(String(corpo))).toEqual({
      nome: 'Garela',
      desempate: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
      premiacaoMensal: true,
    });
  });
});
