import { act, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { LinhaRanking } from '../api/ligas';
import type { AtletaParcial, Parciais } from '../api/parciais';
import { mockLogado, renderRoute } from '../test/render';
import { mockViewport } from '../test/viewport';

function atleta(dados: Partial<AtletaParcial>): AtletaParcial {
  return {
    id: 1,
    apelido: 'Craque',
    posicao: 'ATA',
    clube: 'FLA',
    partida: {
      mandante: 'FLA',
      visitante: 'BAH',
      placarMandante: 2,
      placarVisitante: 0,
      dataHora: '2027-01-30T19:00:00Z',
      status: 'ENCERRADA',
    },
    situacao: 'JOGOU',
    foraDaJanela: false,
    pontos: 15,
    pontosNoTime: 22.5,
    capitao: true,
    scouts: [
      { codigo: 'G', quantidade: 2, pontos: 16 },
      { codigo: 'CA', quantidade: 1, pontos: -1 },
    ],
    ...dados,
  };
}

function linha(dados: Partial<LinhaRanking>): LinhaRanking {
  return {
    usuarioId: 1,
    participante: 'Jogador da Silva',
    timeId: 10,
    time: 'Meu Time',
    eu: true,
    escalou: true,
    posicaoGeral: 2,
    variacaoGeral: 0,
    pontosGeral: 100,
    posicaoRodada: 1,
    variacaoRodada: 0,
    pontosRodada: 22.5,
    maiorPontuacao: 60,
    patrimonio: 100,
    ...dados,
  };
}

const PARCIAIS: Parciais = {
  rodada: {
    temporada: 2027,
    rodada: 3,
    status: 'EM_APURACAO',
    emAndamento: true,
    atualizadoEm: '2027-01-30T23:00:00Z',
  },
  meuTime: {
    id: 10,
    nome: 'Meu Time',
    esquema: '4-3-3',
    pontos: 22.5,
    jogaram: 2,
    atletas: [
      atleta({}),
      atleta({
        id: 2,
        apelido: 'Lento',
        situacao: 'NAO_JOGOU_AINDA',
        pontos: null,
        pontosNoTime: null,
        capitao: false,
        scouts: [],
      }),
      atleta({
        id: 3,
        apelido: 'Adiado',
        foraDaJanela: true,
        pontos: 0,
        pontosNoTime: 0,
        capitao: false,
        scouts: [],
      }),
    ],
    reservas: [],
    substituicoes: [],
  },
  liga: {
    id: 7,
    nome: 'Garela',
    linhas: [
      linha({
        usuarioId: 2,
        eu: false,
        timeId: 20,
        time: 'Furacão',
        posicaoGeral: 1,
        pontosGeral: 150,
        posicaoRodada: 2,
        pontosRodada: 5,
      }),
      linha({}),
    ],
  },
};

const REGRAS = {
  temporada: 2027,
  config: { multiplicadorCapitao: 1.5, partidaForaDaJanela: 'INVALIDA' },
  scouts: [
    { codigo: 'CA', descricao: 'Cartão amarelo', peso: -1, posicoes: [] },
    { codigo: 'G', descricao: 'Gol', peso: 8, posicoes: [] },
  ],
  esquemas: [],
};

const rotas = (parciais: unknown) => ({
  '/api/parciais': { body: parciais },
  '/api/regras': { body: REGRAS },
});

/** Quantas vezes a tela buscou as parciais. */
const buscas = (fetchMock: ReturnType<typeof mockLogado>) =>
  fetchMock.mock.calls.filter(([url]) => String(url).endsWith('/api/parciais')).length;

afterEach(() => vi.useRealTimers());

describe('ParciaisPage', () => {
  it('o reserva que entra no lugar do capitão herda a braçadeira', async () => {
    mockViewport(360);
    const capitaoSaiu: Parciais = {
      ...PARCIAIS,
      meuTime: {
        ...PARCIAIS.meuTime!,
        // O backend move a braçadeira para quem entrou.
        atletas: PARCIAIS.meuTime!.atletas.map((a) => ({ ...a, capitao: false })),
        reservas: [atleta({ id: 30, apelido: 'Banco', capitao: true, scouts: [] })],
        substituicoes: [{ saiu: 1, entrou: 30 }],
      },
    };
    mockLogado('USER', rotas(capitaoSaiu));
    renderRoute('/parciais');

    expect(
      await screen.findByText(/Braçadeira com Banco ×1,5 \(no lugar de Craque\)/),
    ).toBeInTheDocument();
  });

  it('mostra o banco e quem entrou no lugar de quem', async () => {
    mockViewport(360);
    const comBanco: Parciais = {
      ...PARCIAIS,
      meuTime: {
        ...PARCIAIS.meuTime!,
        reservas: [
          atleta({
            id: 30,
            apelido: 'Banco',
            capitao: false,
            pontos: 4,
            pontosNoTime: 4,
            scouts: [],
          }),
        ],
        substituicoes: [{ saiu: 2, entrou: 30 }],
      },
    };
    mockLogado('USER', rotas(comBanco));
    renderRoute('/parciais');

    const banco = await screen.findByRole('region', { name: 'Banco de reservas' });
    expect(banco).toHaveTextContent('Banco entrou no lugar de Lento');
    expect(banco).not.toHaveTextContent('reserva de luxo');
    expect(within(banco).getByText('Banco')).toBeInTheDocument();
    expect(screen.getByText(/2 de 3 jogaram/)).toBeInTheDocument();
  });

  it('no celular os scouts abrem ao tocar, com o capitão multiplicado', async () => {
    mockViewport(360);
    mockLogado('USER', rotas(PARCIAIS));
    const user = userEvent.setup();
    renderRoute('/parciais');

    expect(
      await screen.findByText(/2 de 3 jogaram · Capitão Craque ×1,5 · 1º na rodada/),
    ).toBeInTheDocument();
    const lista = screen.getByRole('list', { name: 'Atletas' });
    const craque = within(lista).getByRole('button', { name: /Craque/ });
    expect(craque).toHaveTextContent('22,50');
    expect(craque).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByText('2 G +16,00')).not.toBeInTheDocument();

    await user.click(craque);
    expect(screen.getByText('2 G +16,00')).toHaveClass('text-success');
    expect(screen.getByText('CA -1,00')).toHaveClass('text-danger');
    expect(screen.getByText('Jogou · FLA 2 x 0 BAH')).toBeInTheDocument();

    expect(within(lista).getByRole('button', { name: /Lento/ })).toHaveTextContent(
      'Não jogou ainda',
    );
    expect(within(lista).getByRole('button', { name: /Adiado/ })).toHaveTextContent(
      'fora da rodada',
    );
  });

  it('na web mostra os scouts abertos, a legenda e a liga', async () => {
    mockViewport(1366);
    mockLogado('USER', rotas(PARCIAIS));
    const user = userEvent.setup();
    renderRoute('/parciais');

    expect(await screen.findByText('2 G +16,00')).toBeInTheDocument();
    expect(screen.getByText('Partida fora da rodada: vale 0.')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'Legenda dos scouts' })).toBeInTheDocument();
    expect(screen.getByText('Cartão amarelo')).toBeInTheDocument();

    const itens = () =>
      within(screen.getByRole('list', { name: 'Classificação' })).getAllByRole('listitem');
    expect(itens()[0]).toHaveTextContent('Meu Time');
    await user.click(screen.getByRole('button', { name: 'Geral' }));
    expect(itens()[0]).toHaveTextContent('Furacão');
  });

  it('com a rodada em andamento atualiza a cada minuto', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const fetchMock = mockLogado('USER', rotas(PARCIAIS));
    renderRoute('/parciais');
    await screen.findByRole('list', { name: 'Atletas' });
    const antes = buscas(fetchMock);
    await act(() => vi.advanceTimersByTimeAsync(61_000));
    expect(buscas(fetchMock)).toBe(antes + 1);
  });

  it('com a rodada consolidada não fica buscando', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const fetchMock = mockLogado(
      'USER',
      rotas({
        ...PARCIAIS,
        rodada: { ...PARCIAIS.rodada, status: 'CONSOLIDADA', emAndamento: false },
      }),
    );
    renderRoute('/parciais');
    expect(
      await screen.findByText('Resultado da rodada 3, a última encerrada.'),
    ).toBeInTheDocument();
    const antes = buscas(fetchMock);
    await act(() => vi.advanceTimersByTimeAsync(130_000));
    expect(buscas(fetchMock)).toBe(antes);
  });

  it('antes da primeira rodada mostra o vazio; sem time, convida a criar', async () => {
    mockLogado(
      'USER',
      rotas({
        rodada: { ...PARCIAIS.rodada, rodada: null, status: null, emAndamento: false },
        meuTime: null,
        liga: null,
      }),
    );
    const { unmount } = renderRoute('/parciais');
    expect(
      await screen.findByRole('heading', { name: 'Nenhuma rodada em andamento' }),
    ).toBeInTheDocument();
    unmount();

    mockLogado('USER', rotas({ ...PARCIAIS, meuTime: null }));
    renderRoute('/parciais');
    expect(
      await screen.findByRole('heading', { name: 'Você ainda não tem um time' }),
    ).toBeInTheDocument();
  });

  it('mostra o erro com "Tentar de novo"', async () => {
    mockLogado('USER', { '/api/parciais': { status: 500 } });
    renderRoute('/parciais');
    expect(await screen.findByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument();
  });
});

describe('TimePage com a rodada em andamento', () => {
  it('mostra as parciais do time', async () => {
    mockLogado('USER', {
      '/api/regras': { body: REGRAS },
      '/api/times/20': {
        body: { id: 20, nome: 'Furacão', escudo: null, temporada: 2027, patrimonio: 100 },
      },
      '/api/mercado/status': {
        body: { temporada: 2027, rodada: 3, status: 'FECHADO', aberto: false },
      },
      '/api/times/20/rodadas/3': {
        body: {
          rodada: 3,
          statusRodada: 'EM_APURACAO',
          mercadoAberto: false,
          time: { id: 20, nome: 'Furacão', escudo: null },
          esquema: '4-3-3',
          custo: 90,
          pontos: null,
          atletas: [
            { id: 1, apelido: 'Craque', posicao: 'ATA', clube: null, precoCompra: 9, pontos: null },
          ],
        },
      },
      '/api/parciais/times/20': {
        body: { rodada: PARCIAIS.rodada, time: { ...PARCIAIS.meuTime, id: 20, pontos: 31.4 } },
      },
    });
    renderRoute('/liga/times/20');
    expect(await screen.findByText('31,40')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Atletas' })).toBeInTheDocument();
  });
});
