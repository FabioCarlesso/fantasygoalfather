import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Partida } from '../api/mercado';
import { mockApi, renderWithQuery } from '../test/render';
import { JogosDaRodada } from './JogosDaRodada';

const STATUS = {
  temporada: 2027,
  rodada: 5,
  status: 'ABERTO',
  aberto: true,
  fechamentoMercado: '2027-05-09T18:59:00Z',
  fechamentoCalculado: false,
  agora: '2027-05-08T12:00:00Z',
};

const clube = (id: number, nome: string, abreviacao: string) => ({
  id,
  nome,
  abreviacao,
  escudoUrl: id === 1 ? 'https://exemplo.test/fla.png' : null,
});

const jogo = (dados: Partial<Partida>): Partida => ({
  id: 1,
  rodada: 5,
  casa: clube(1, 'Flamengo', 'FLA'),
  visitante: clube(2, 'Palmeiras', 'PAL'),
  placarCasa: null,
  placarVisitante: null,
  dataHora: '2027-05-09T19:00:00Z',
  status: 'AGENDADA',
  ...dados,
});

const PARTIDAS: Partida[] = [
  // Fora de ordem de propósito: a lista sai por data e hora.
  jogo({
    id: 3,
    casa: clube(5, 'Grêmio', 'GRE'),
    visitante: clube(6, 'Inter', 'INT'),
    dataHora: '2027-05-10T23:30:00Z',
  }),
  jogo({ id: 1 }),
  jogo({
    id: 2,
    casa: clube(3, 'Santos', 'SAN'),
    visitante: clube(4, 'Bahia', 'BAH'),
    dataHora: '2027-05-09T21:30:00Z',
    status: 'EM_ANDAMENTO',
    placarCasa: 1,
    placarVisitante: 0,
  }),
  jogo({
    id: 4,
    casa: clube(7, 'Ceará', 'CEA'),
    visitante: clube(8, 'Sport', 'SPT'),
    status: 'ADIADA',
    dataHora: null,
  }),
];

describe('JogosDaRodada', () => {
  it('lista os jogos da rodada do mercado por dia, com horário de Brasília, placar e situação', async () => {
    const fetchMock = mockApi({
      '/api/mercado/status': { body: STATUS },
      '/api/rodadas/5/partidas': { body: { content: PARTIDAS } },
    });
    renderWithQuery(<JogosDaRodada />);

    const card = await screen.findByRole('region', { name: 'Jogos da rodada 5' });
    const domingo = await within(card).findByRole('region', { name: 'Dom 09/05' });
    const jogos = within(domingo).getAllByRole('listitem');
    expect(jogos.map((j) => j.getAttribute('aria-label'))).toEqual([
      'Flamengo x Palmeiras',
      'Santos x Bahia',
    ]);
    // 19:00 UTC = 16:00 em Brasília. Sem escudo, a sigla aparece no lugar dele (PAL).
    expect(jogos[0]).toHaveTextContent('16:00FLAFlamengoxPALPALPalmeiras');
    expect(jogos[1]).toHaveTextContent('Ao vivo');
    expect(jogos[1]).toHaveTextContent('1 x 0');
    // 23:30 UTC de segunda = 20:30 de segunda em Brasília.
    expect(within(card).getByRole('region', { name: 'Seg 10/05' })).toHaveTextContent('20:30');
    const semData = within(card).getByRole('region', { name: 'Sem data definida' });
    expect(semData).toHaveTextContent('Adiado');
    expect(
      fetchMock.mock.calls.some(([url]) => String(url).startsWith('/api/rodadas/5/partidas')),
    ).toBe(true);
  });

  it('avisa quando a rodada ainda não tem jogos', async () => {
    mockApi({
      '/api/mercado/status': { body: STATUS },
      '/api/rodadas/5/partidas': { body: { content: [] } },
    });
    renderWithQuery(<JogosDaRodada />);
    expect(await screen.findByText(/ainda não foram marcados/)).toBeInTheDocument();
  });

  it('recolhido, só busca os jogos quando alguém abre', async () => {
    const fetchMock = mockApi({
      '/api/mercado/status': { body: STATUS },
      '/api/rodadas/5/partidas': { body: { content: PARTIDAS } },
    });
    const user = userEvent.setup();
    renderWithQuery(<JogosDaRodada recolhivel />);

    const resumo = await screen.findByText('Jogos da rodada 5', { selector: 'summary' });
    const buscouJogos = () =>
      fetchMock.mock.calls.some(([url]) => String(url).startsWith('/api/rodadas/5/partidas'));
    expect(buscouJogos()).toBe(false);
    await user.click(resumo);
    expect(
      await screen.findByRole('listitem', { name: 'Flamengo x Palmeiras' }),
    ).toBeInTheDocument();
    expect(buscouJogos()).toBe(true);
  });
});
