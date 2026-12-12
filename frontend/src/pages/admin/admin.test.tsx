import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { CicloAdmin, PartidaAdmin } from '../../api/admin';
import { mockLogado, renderRoute } from '../../test/render';
import { mockViewport } from '../../test/viewport';

type Fetch = ReturnType<typeof mockLogado>;

/** Corpos JSON enviados a um método e caminho. */
function enviados(fetchMock: Fetch, metodo: string, caminho: string): unknown[] {
  return fetchMock.mock.calls
    .filter(([url, init]) => init?.method === metodo && String(url).split('?')[0] === caminho)
    .map(([, init]) => (init?.body ? JSON.parse(String(init.body)) : null));
}

const CICLO: CicloAdmin = {
  temporada: 2027,
  rodada: 3,
  status: 'EM_APURACAO',
  atual: true,
  mercadoAberto: false,
  fechamentoMercado: '2027-01-27T21:29:00Z',
  fechamentoCalculado: false,
  marcos: { ultimaApuracaoEm: null, consolidadaEm: null },
  partidas: { total: 1, encerradas: 0, prontas: 0, foraDaJanela: 0 },
  pontuacoes: 0,
  transicoesPermitidas: ['CONSOLIDADA'],
  detalhes: [
    {
      id: 7,
      dataHora: '2027-01-27T21:30:00Z',
      status: 'AGENDADA',
      casa: 'ALF',
      visitante: 'BET',
      placarCasa: null,
      placarVisitante: null,
      situacao: 'NAO_ENCERRADA',
      atletasComScouts: 0,
      buscaDefinitiva: false,
      resultadoManual: false,
      scoutsManuais: false,
    },
  ],
  pendencias: ['ALF x BET: não encerrada'],
  podeReprocessar: true,
};

const RESUMO = {
  situacao: 'EXECUTADO',
  rodada: 3,
  status: 'CONSOLIDADA',
  acoes: ['Rodada 3 consolidada'],
  pendencias: [],
};

const atleta = (id: number, apelido: string, dados = {}) => ({
  id,
  apelido,
  posicao: 'ATA' as const,
  clubeId: 1,
  entrouEmCampo: null,
  minutos: null,
  scouts: {},
  manuais: [],
  participacaoManual: false,
  ...dados,
});

const PARTIDA: PartidaAdmin = {
  id: 7,
  rodada: 3,
  statusRodada: 'EM_APURACAO',
  dataHora: '2027-01-27T21:30:00Z',
  status: 'AGENDADA',
  casa: { id: 1, nome: 'Alfa', abreviacao: 'ALF' },
  visitante: { id: 2, nome: 'Beta', abreviacao: 'BET' },
  placarCasa: null,
  placarVisitante: null,
  situacao: 'NAO_ENCERRADA',
  naApi: true,
  resultadoManual: false,
  scoutsManuais: false,
  atletas: [
    atleta(11, 'Artilheiro'),
    atleta(12, 'Reserva', { entrouEmCampo: true, minutos: 30, scouts: { G: 2 } }),
    atleta(13, 'Goleirão', { posicao: 'GOL' }),
    atleta(21, 'Visitante', { clubeId: 2 }),
  ],
};

const REGRAS = {
  temporada: 2027,
  config: {},
  esquemas: [],
  scouts: [
    { codigo: 'G', descricao: 'Gol', peso: 8, posicoes: ['GOL', 'LAT', 'ZAG', 'MEI', 'ATA'] },
    { codigo: 'DE', descricao: 'Defesa', peso: 1, posicoes: ['GOL'] },
    { codigo: 'V', descricao: 'Vitória', peso: 1, posicoes: ['TEC'] },
  ],
};

const URL_PARTIDA = '/api/admin/partidas/7';
const ROTAS_PARTIDA = {
  [URL_PARTIDA]: { body: PARTIDA },
  '/api/regras': { body: REGRAS },
  [`${URL_PARTIDA}/scouts`]: { body: PARTIDA },
  [`${URL_PARTIDA}/resultado`]: { body: { ...PARTIDA, resultadoManual: true } },
  [`${URL_PARTIDA}/pronta`]: { body: { ...PARTIDA, scoutsManuais: true } },
};

beforeEach(() => {
  mockViewport(1200);
});

describe('acesso ao painel', () => {
  it.each([
    '/admin',
    '/admin/rodada',
    '/admin/partidas/7',
    '/admin/atletas',
    '/admin/patrimonio',
    '/admin/saude',
    '/admin/auditoria',
  ])('USER não entra em %s nem chama a API do painel', async (rota) => {
    const fetchMock = mockLogado('USER');
    renderRoute(rota);
    await screen.findByRole('navigation', { name: /principal/i });
    expect(screen.queryByRole('link', { name: /Auditoria/ })).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/api/admin'))).toBe(false);
  });

  it('o menu leva às telas', async () => {
    mockLogado('ADMIN');
    renderRoute('/admin');
    const menu = await screen.findByRole('navigation', { name: 'Painel' });
    expect(
      within(menu)
        .getAllByRole('link')
        .map((l) => l.getAttribute('href')),
    ).toEqual([
      '/admin/rodada',
      '/admin/atletas',
      '/admin/patrimonio',
      '/admin/usuarios',
      '/liga/gestao',
      '/admin/saude',
      '/admin/auditoria',
    ]);
  });
});

describe('RodadaAdminPage', () => {
  const rotas = {
    '/api/admin/rodadas/ciclo': { body: CICLO },
    'POST /api/admin/rodadas/3/status': { body: RESUMO },
    'POST /api/admin/rodadas/3/reprocessamento': { body: RESUMO },
    'POST /api/admin/rodadas/3/apuracao': { body: RESUMO },
  };

  it('só consolida depois de confirmar na própria tela, com as pendências à vista', async () => {
    const user = userEvent.setup();
    const confirmar = vi.spyOn(window, 'confirm');
    const fetchMock = mockLogado('ADMIN', rotas);
    renderRoute('/admin/rodada');

    const botao = await screen.findByRole('button', { name: 'Consolidar rodada' });
    await user.click(botao);
    let dialogo = screen.getByRole('alertdialog', { name: 'Consolidar a rodada 3?' });
    expect(within(dialogo).getByText('ALF x BET: não encerrada')).toBeInTheDocument();
    expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toHaveFocus();

    // O foco não escapa do diálogo, e Esc cancela devolvendo o foco.
    await user.tab();
    await user.tab();
    expect(within(dialogo).getByRole('button', { name: 'Cancelar' })).toHaveFocus();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(botao).toHaveFocus();
    expect(enviados(fetchMock, 'POST', '/api/admin/rodadas/3/status')).toHaveLength(0);

    await user.click(botao);
    dialogo = screen.getByRole('alertdialog');
    await user.click(within(dialogo).getByRole('button', { name: 'Consolidar rodada' }));
    expect(await screen.findByText('Rodada 3 consolidada')).toBeInTheDocument();
    expect(enviados(fetchMock, 'POST', '/api/admin/rodadas/3/status')).toEqual([
      { status: 'CONSOLIDADA' },
    ]);
    expect(confirmar).not.toHaveBeenCalled();
  });

  it('reprocessa com confirmação e apura sem', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', rotas);
    renderRoute('/admin/rodada');

    await user.click(await screen.findByRole('button', { name: 'Apurar agora' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'POST', '/api/admin/rodadas/3/apuracao')).toHaveLength(1),
    );
    await user.click(await screen.findByRole('button', { name: 'Reprocessar rodada' }));
    expect(enviados(fetchMock, 'POST', '/api/admin/rodadas/3/reprocessamento')).toHaveLength(0);
    await user.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Reprocessar rodada' }),
    );
    await waitFor(() =>
      expect(enviados(fetchMock, 'POST', '/api/admin/rodadas/3/reprocessamento')).toHaveLength(1),
    );
  });

  it('mostra só as ações do estado e a recusa do backend', async () => {
    const user = userEvent.setup();
    mockLogado('ADMIN', {
      '/api/admin/rodadas/ciclo': {
        body: {
          ...CICLO,
          status: 'ABERTO',
          transicoesPermitidas: ['FECHADO'],
          podeReprocessar: false,
        },
      },
      'POST /api/admin/rodadas/3/status': { status: 409, body: { detail: 'Transição inválida.' } },
    });
    renderRoute('/admin/rodada');

    await user.click(await screen.findByRole('button', { name: 'Fechar mercado' }));
    expect(screen.queryByRole('button', { name: /Consolidar|Reprocessar/ })).toBeNull();
    await user.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Fechar mercado' }),
    );
    expect(await screen.findByRole('alert')).toHaveTextContent('Transição inválida.');
  });

  it('lista as partidas e trata rodada inexistente', async () => {
    mockLogado('ADMIN', rotas);
    const { unmount } = renderRoute('/admin/rodada');
    const link = await screen.findByRole('link', { name: /ALF x BET/ });
    expect(link).toHaveAttribute('href', '/admin/partidas/7');
    expect(link).toHaveTextContent('Não encerrada');
    unmount();

    renderRoute('/admin/rodada?rodada=99');
    expect(await screen.findByRole('link', { name: 'Ir para a rodada atual' })).toBeInTheDocument();
  });
});

describe('PartidaAdminPage', () => {
  it('na web, envia só o que mudou na grade', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', ROTAS_PARTIDA);
    renderRoute('/admin/partidas/7');

    const grade = await screen.findByRole('table', { name: 'Scouts dos atletas' });
    expect(within(grade).queryByText('Visitante')).not.toBeInTheDocument();
    // Scout só de técnico não vira coluna; o de goleiro só existe para o goleiro.
    expect(within(grade).queryByText('V')).not.toBeInTheDocument();
    expect(within(grade).queryByLabelText('Defesa de Artilheiro')).not.toBeInTheDocument();
    expect(within(grade).getByLabelText('Defesa de Goleirão')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Salvar scouts' })).toBeDisabled();

    await user.type(within(grade).getByLabelText('Minutos de Artilheiro'), '90');
    await user.type(within(grade).getByLabelText('Gol de Artilheiro'), '1');
    await user.clear(within(grade).getByLabelText('Gol de Reserva'));
    await user.click(screen.getByRole('button', { name: 'Beta' }));
    await user.click(screen.getByRole('button', { name: 'Alfa' }));
    await user.click(screen.getByRole('button', { name: 'Salvar scouts (2 atletas)' }));

    await waitFor(() =>
      expect(enviados(fetchMock, 'PUT', `${URL_PARTIDA}/scouts`)).toEqual([
        {
          atletas: [
            { atletaId: 11, entrouEmCampo: true, minutos: 90, scouts: { G: 1 } },
            { atletaId: 12, scouts: { G: 0 } },
          ],
        },
      ]),
    );
    expect(await screen.findByRole('button', { name: 'Salvar scouts' })).toBeDisabled();
  });

  it('no celular, cada atleta é um cartão que abre os campos', async () => {
    mockViewport(360);
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', ROTAS_PARTIDA);
    renderRoute('/admin/partidas/7');

    const lista = await screen.findByRole('list', { name: 'Scouts dos atletas' });
    expect(screen.queryByRole('table')).not.toBeInTheDocument();
    expect(within(lista).queryByLabelText('Gol de Artilheiro')).not.toBeInTheDocument();
    expect(within(lista).getByText('30 min · G 2')).toBeInTheDocument();

    await user.click(within(lista).getByRole('button', { name: /Artilheiro/ }));
    await user.type(within(lista).getByLabelText('Gol de Artilheiro'), '3');
    await user.click(within(lista).getByLabelText('Artilheiro jogou'));
    await user.click(screen.getByRole('button', { name: 'Salvar scouts (1 atleta)' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'PUT', `${URL_PARTIDA}/scouts`)).toEqual([
        { atletas: [{ atletaId: 11, entrouEmCampo: true, scouts: { G: 3 } }] },
      ]),
    );
  });

  it('não perde o digitado quando o backend recusa', async () => {
    const user = userEvent.setup();
    mockLogado('ADMIN', {
      ...ROTAS_PARTIDA,
      [`${URL_PARTIDA}/scouts`]: { status: 409, body: { detail: 'A rodada já fechou.' } },
    });
    renderRoute('/admin/partidas/7');
    await user.type(await screen.findByLabelText('Gol de Artilheiro'), '1');
    await user.click(screen.getByRole('button', { name: 'Salvar scouts (1 atleta)' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('A rodada já fechou.');
    expect(screen.getByLabelText('Gol de Artilheiro')).toHaveValue(1);
  });

  it('encerra com placar, devolve ao automático e dá como pronta', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', ROTAS_PARTIDA);
    renderRoute('/admin/partidas/7');

    await user.selectOptions(await screen.findByLabelText('Status'), 'ENCERRADA');
    await user.type(screen.getByLabelText('Gols ALF'), '2');
    await user.type(screen.getByLabelText('Gols BET'), '0');
    await user.click(screen.getByRole('button', { name: 'Salvar resultado' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'PUT', `${URL_PARTIDA}/resultado`)).toEqual([
        { status: 'ENCERRADA', placarCasa: 2, placarVisitante: 0 },
      ]),
    );
    await user.click(await screen.findByRole('button', { name: 'Devolver ao automático' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'DELETE', `${URL_PARTIDA}/resultado`)).toHaveLength(1),
    );
    await user.click(screen.getByRole('button', { name: 'Dar como pronta' }));
    expect(await screen.findByRole('button', { name: 'Voltar a usar a API' })).toBeInTheDocument();
    expect(enviados(fetchMock, 'PUT', `${URL_PARTIDA}/pronta`)).toHaveLength(1);
  });

  it('adia sem mandar placar', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', ROTAS_PARTIDA);
    renderRoute('/admin/partidas/7');
    await user.selectOptions(await screen.findByLabelText('Status'), 'ADIADA');
    expect(screen.queryByLabelText('Gols ALF')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Salvar resultado' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'PUT', `${URL_PARTIDA}/resultado`)).toEqual([
        { status: 'ADIADA', placarCasa: null, placarVisitante: null },
      ]),
    );
  });
});

describe('AtletasAdminPage', () => {
  const ATLETAS = '/api/admin/mercado/atletas';
  const linha = (id: number, apelido: string, statusOrigem: string) => ({
    id,
    nome: apelido,
    apelido,
    posicao: 'ATA',
    clube: { id: 1, nome: 'Alfa', abreviacao: 'ALF' },
    status: 'PROVAVEL',
    statusOrigem,
  });

  it('filtra, corrige e devolve ao automático', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', {
      [ATLETAS]: {
        body: {
          content: [linha(5, 'Pedro', 'AUTOMATICO'), linha(6, 'Yuri', 'MANUAL')],
          page: { size: 50, number: 0, totalElements: 2, totalPages: 1 },
        },
      },
      '/api/clubes': {
        body: {
          content: [{ id: 1, nome: 'Alfa', abreviacao: 'ALF' }],
          page: { size: 200, number: 0, totalElements: 1, totalPages: 1 },
        },
      },
      [`${ATLETAS}/5/status`]: {},
      [`${ATLETAS}/6/status`]: { status: 204 },
    });
    renderRoute('/admin/atletas');

    const pedro = await screen.findByRole('listitem', { name: 'Pedro' });
    expect(within(pedro).queryByRole('button', { name: 'Automático' })).not.toBeInTheDocument();
    await user.selectOptions(within(pedro).getByLabelText('Mudar status de Pedro'), 'DUVIDA');
    await waitFor(() =>
      expect(enviados(fetchMock, 'PUT', `${ATLETAS}/5/status`)).toEqual([{ status: 'DUVIDA' }]),
    );
    const yuri = screen.getByRole('listitem', { name: 'Yuri' });
    await waitFor(() =>
      expect(within(yuri).getByRole('button', { name: 'Automático' })).toBeEnabled(),
    );
    await user.click(within(yuri).getByRole('button', { name: 'Automático' }));
    await waitFor(() =>
      expect(enviados(fetchMock, 'DELETE', `${ATLETAS}/6/status`)).toHaveLength(1),
    );

    await screen.findByRole('option', { name: 'Alfa' });
    await user.selectOptions(screen.getByLabelText('Clube'), '1');
    await user.selectOptions(screen.getByLabelText('Origem'), 'MANUAL');
    await user.type(screen.getByLabelText('Nome'), 'yu{Enter}');
    await waitFor(() => {
      const urls = fetchMock.mock.calls.map(([url]) => String(url));
      expect(urls).toContain(`${ATLETAS}?clube=1&origem=MANUAL&busca=yu&page=0`);
    });
  });
});

describe('SaudeAdminPage e AuditoriaAdminPage', () => {
  it('mostra jobs, cota e erros', async () => {
    const falha = {
      id: 1,
      job: 'ciclo-apuracao',
      rodada: 3,
      status: 'FALHA',
      inicio: '2027-01-27T21:30:00Z',
      duracaoMs: 1500,
      erro: 'Tempo esgotado',
    };
    mockLogado('ADMIN', {
      '/api/admin/observabilidade': {
        body: {
          jobs: [
            { job: 'ciclo-apuracao', intervaloMaximo: null, ultimaExecucao: falha, atrasado: true },
          ],
          ultimasExecucoes: [],
          falhasRecentes: [falha],
          alertasRecentes: [],
          cota: { consumoHoje: 85, limiteDiario: 100, percentual: 85, percentualAlerta: 80 },
          alertas: { discord: false, telegram: false },
        },
      },
    });
    renderRoute('/admin/saude');
    expect(await screen.findByRole('progressbar', { name: 'Cota usada' })).toHaveAttribute(
      'aria-valuenow',
      '85',
    );
    expect(
      within(screen.getByRole('list', { name: 'Erros' })).getByText('Tempo esgotado'),
    ).toBeInTheDocument();
    expect(screen.getByText('Atrasado')).toBeInTheDocument();
    expect(screen.getByText(/Nenhum canal configurado/)).toBeInTheDocument();
  });

  it('mostra o erro da saúde com nova tentativa', async () => {
    mockLogado('ADMIN', { '/api/admin/observabilidade': { status: 500 } });
    renderRoute('/admin/saude');
    expect(await screen.findByRole('button', { name: 'Tentar de novo' })).toBeInTheDocument();
  });

  it('lista, filtra e pagina a auditoria', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', {
      '/api/admin/auditoria': {
        body: {
          content: [
            {
              id: 9,
              quando: '2027-01-27T21:30:00Z',
              usuario: 'Chefe (chefe)',
              acao: 'POST /api/admin/usuarios/{id}/link',
              caminho: '/api/admin/usuarios/4/link',
              resultado: 'FALHA',
              statusHttp: 404,
              detalhe: 'Participante não encontrado.',
            },
          ],
          page: { size: 1, number: 0, totalElements: 2, totalPages: 2 },
        },
      },
    });
    renderRoute('/admin/auditoria');
    const acoes = await screen.findByRole('list', { name: 'Ações' });
    const item = within(acoes).getByRole('listitem');
    expect(item).toHaveTextContent('Gerou um link de acesso');
    expect(item).toHaveTextContent('Chefe (chefe)');
    expect(item).toHaveTextContent('Falha (404)');

    await user.selectOptions(screen.getByLabelText('Resultado'), 'FALHA');
    await user.click(await screen.findByRole('button', { name: 'Próxima' }));
    await waitFor(() =>
      expect(fetchMock.mock.calls.map(([url]) => String(url))).toContain(
        '/api/admin/auditoria?resultado=FALHA&page=1',
      ),
    );
  });
});

describe('PatrimonioAdminPage', () => {
  const CREDITO = {
    id: 1,
    valor: 10,
    motivo: 'Patrocínio Empresa XYZ',
    rodada: 5,
    criadoPor: 'Chefe',
    criadoEm: '2027-03-01T12:00:00Z',
    estornadoEm: null,
    situacao: 'VALE' as const,
    estornavel: true,
  };
  const CREDITOS = '/api/admin/patrimonio/creditos';

  beforeEach(() => mockViewport(1366));

  it('mostra a prévia, confirma na própria tela e dá o crédito', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', {
      [CREDITOS]: { body: { temporada: 2027, rodadaDoNovo: 5, times: 14, creditos: [] } },
      [`POST ${CREDITOS}`]: { status: 201, body: CREDITO },
    });
    renderRoute('/admin/patrimonio');

    expect(await screen.findByText('Nenhum crédito dado nesta temporada.')).toBeInTheDocument();
    const dar = screen.getByRole('button', { name: 'Dar crédito' });
    expect(dar).toBeDisabled();

    await user.type(screen.getByLabelText('Valor (C$)'), '10,5');
    await user.type(screen.getByLabelText('Motivo'), '  Patrocínio Empresa XYZ ');
    expect(screen.getByText('+C$ 10,50 para 14 times a partir da rodada 5.')).toBeInTheDocument();
    await user.click(dar);

    const dialogo = screen.getByRole('alertdialog', { name: 'Dar crédito a todos os times?' });
    expect(dialogo).toHaveTextContent('“Patrocínio Empresa XYZ”');
    expect(enviados(fetchMock, 'POST', CREDITOS)).toHaveLength(0);
    await user.click(within(dialogo).getByRole('button', { name: 'Dar crédito' }));

    expect(
      await screen.findByText(/dado a todos os times a partir da rodada 5/),
    ).toBeInTheDocument();
    expect(enviados(fetchMock, 'POST', CREDITOS)).toEqual([
      { valor: 10.5, motivo: 'Patrocínio Empresa XYZ' },
    ]);
  });

  it('recusa valor inválido sem chamar a API', async () => {
    const user = userEvent.setup();
    mockLogado('ADMIN', {
      [CREDITOS]: { body: { temporada: 2027, rodadaDoNovo: 5, times: 14, creditos: [] } },
    });
    renderRoute('/admin/patrimonio');

    await user.type(await screen.findByLabelText('Motivo'), 'Bônus');
    for (const valor of ['0', '-5', '1,234', 'abc']) {
      await user.clear(screen.getByLabelText('Valor (C$)'));
      await user.type(screen.getByLabelText('Valor (C$)'), valor);
      expect(screen.getByRole('button', { name: 'Dar crédito' })).toBeDisabled();
    }
  });

  it('estorna com confirmação e mostra a recusa do backend', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('ADMIN', {
      [CREDITOS]: {
        body: {
          temporada: 2027,
          rodadaDoNovo: 5,
          times: 14,
          creditos: [
            CREDITO,
            {
              ...CREDITO,
              id: 2,
              motivo: 'Antigo',
              situacao: 'CONSOLIDADO',
              rodada: 2,
              estornavel: false,
            },
            { ...CREDITO, id: 3, motivo: 'Em apuração', rodada: 4, estornavel: false },
          ],
        },
      },
      [`POST ${CREDITOS}/1/estorno`]: {
        status: 409,
        body: { detail: 'A rodada 5 já foi consolidada com este crédito' },
      },
    });
    renderRoute('/admin/patrimonio');

    const lista = await screen.findByRole('list', { name: 'Créditos' });
    expect(within(lista).getAllByText('Valendo')).toHaveLength(2);
    expect(within(lista).getByText('Consolidado')).toBeInTheDocument();
    // Só o que ainda vale pode ser estornado.
    expect(within(lista).getAllByRole('button', { name: /^Estornar/ })).toHaveLength(1);

    await user.click(screen.getByRole('button', { name: 'Estornar Patrocínio Empresa XYZ' }));
    const dialogo = screen.getByRole('alertdialog', { name: 'Estornar o crédito?' });
    await user.click(within(dialogo).getByRole('button', { name: 'Estornar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('já foi consolidada');
    expect(enviados(fetchMock, 'POST', `${CREDITOS}/1/estorno`)).toHaveLength(1);
  });

  it('temporada encerrada não oferece novo crédito', async () => {
    mockLogado('ADMIN', {
      [CREDITOS]: { body: { temporada: 2027, rodadaDoNovo: null, times: 14, creditos: [] } },
    });
    renderRoute('/admin/patrimonio');
    expect(await screen.findByText(/já terminou/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Dar crédito' })).not.toBeInTheDocument();
  });
});
