import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it } from 'vitest';
import {
  atletaMercado,
  escalacaoCom,
  REGRAS,
  rotasDoJogo,
  SEM_TIME,
  STATUS_ABERTO,
  STATUS_FECHADO,
  TIME,
  TIME_COMPLETO,
} from '../test/jogo';
import { mockLogado, renderRoute } from '../test/render';
import { mockViewport } from '../test/viewport';

const ESCALACAO = '/api/times/meu/escalacao';
const COMPLETO = rotasDoJogo({ escalacao: escalacaoCom(TIME_COMPLETO, 9) });

function corpoDoPut(fetchMock: ReturnType<typeof mockLogado>, caminho: string) {
  const chamada = fetchMock.mock.calls.find(
    ([url, init]) => String(url).endsWith(caminho) && init?.method === 'PUT',
  );
  return JSON.parse(String(chamada?.[1]?.body)) as unknown;
}

const botao = (name: string | RegExp) => screen.getByRole('button', { name });
const acharBotao = (name: string | RegExp) => screen.findByRole('button', { name });
const campo = () => screen.getByRole('group', { name: 'Campo' });
const card = (apelido: string) => screen.getByText(apelido).closest('li')!;
const esquema = () => screen.getByRole('combobox', { name: 'Esquema' });
const acharEsquema = () => screen.findByRole('combobox', { name: 'Esquema' });
/** O card "Escalados" começa recolhido (#65). */
async function abrirEscalados(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByText(/^Escalados \(/));
}

describe('montagem no celular', () => {
  beforeEach(() => {
    mockViewport(360);
  });

  it('primeiro acesso: cria o time e abre o campo vazio', async () => {
    const user = userEvent.setup();
    const rotas = { ...rotasDoJogo(), '/api/times/meu': SEM_TIME };
    const fetchMock = mockLogado('USER', {
      ...rotas,
      'PUT /api/times/meu': { status: 201, body: TIME },
    });
    renderRoute('/escalacao');

    await user.type(await screen.findByLabelText('Nome do time'), 'Timão NUTS');
    await user.click(botao('Criar time'));

    expect(await screen.findByRole('group', { name: 'Campo' })).toBeInTheDocument();
    expect(corpoDoPut(fetchMock, '/api/times/meu')).toEqual({ nome: 'Timão NUTS', escudo: null });
  });

  it('avisa quando o nome do time já está em uso', async () => {
    const user = userEvent.setup();
    mockLogado('USER', {
      ...rotasDoJogo(),
      '/api/times/meu': SEM_TIME,
      'PUT /api/times/meu': {
        status: 409,
        body: { codigo: 'NOME_EM_USO', detail: 'Já existe um time chamado Barriguense' },
      },
    });
    renderRoute('/mercado');

    await user.type(await screen.findByLabelText('Nome do time'), 'Barriguense');
    await user.click(botao('Criar time'));
    expect(await screen.findByRole('alert')).toHaveTextContent('chamado Barriguense');
  });

  it('vaga → mercado da posição → volta ao campo, mantendo o rascunho, até salvar', async () => {
    const user = userEvent.setup();
    const fetchMock = mockLogado('USER', {
      ...rotasDoJogo(),
      [`PUT ${ESCALACAO}`]: { body: escalacaoCom(TIME_COMPLETO, 9) },
    });
    renderRoute('/escalacao');

    await acharBotao('Escolher GOL');
    for (const { apelido, posicao } of TIME_COMPLETO) {
      await user.click(screen.getAllByRole('button', { name: `Escolher ${posicao}` })[0]!);
      await user.click(await acharBotao(`Escalar ${apelido}`));
      await screen.findByRole('heading', { level: 1, name: 'Escalação' });
    }
    expect(screen.queryByRole('button', { name: /^Escolher/ })).not.toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Pendências' })).toHaveTextContent(
      /^Escolha o capitão$/,
    );
    expect(botao('Salvar time')).toBeDisabled();

    await user.click(botao('Ações de ATA 9'));
    await user.click(botao(/^Tornar capitão/));
    expect(botao('Ações de ATA 9 (capitão)')).toBeInTheDocument();
    await user.click(botao('Salvar time'));

    expect(await screen.findByText('Time salvo para a rodada 1.')).toBeInTheDocument();
    expect(corpoDoPut(fetchMock, ESCALACAO)).toEqual({
      esquema: '4-3-3',
      atletas: TIME_COMPLETO.map((a) => a.id),
      capitao: 9,
      reservas: [],
      reservaLuxo: null,
    });
  }, 20_000);

  it('banco de reservas: escolhe pelo mercado da posição, respeita o preço e salva junto', async () => {
    const user = userEvent.setup();
    const zagBarato = atletaMercado(20, 'ZAG', { apelido: 'Zagueirinho', preco: 5 });
    const zagCaro = atletaMercado(21, 'ZAG', { apelido: 'Zagueirão', preco: 15 });
    const fetchMock = mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9),
        atletas: [...TIME_COMPLETO, zagBarato, zagCaro],
      }),
      [`PUT ${ESCALACAO}`]: { body: escalacaoCom(TIME_COMPLETO, 9) },
    });
    renderRoute('/escalacao');

    await user.click(await acharBotao('Adicionar reserva de ZAG'));
    // Mercado da posição em modo reserva: o caro (acima do titular mais barato, C$ 8) não pode e começa oculto.
    expect(await screen.findByText(/não pode escalar agora estão ocultos/)).toBeInTheDocument();
    expect(screen.queryByText('Zagueirão')).not.toBeInTheDocument();
    await user.click(botao('Mostrar todos'));
    expect(botao('Pôr Zagueirão no banco')).toBeDisabled();
    expect(card('Zagueirão')).toHaveTextContent('pode custar até C$ 8.00');
    await user.click(botao('Pôr Zagueirinho no banco'));

    await screen.findByRole('heading', { level: 1, name: 'Escalação' });
    expect(screen.getByText('Zagueirinho')).toBeInTheDocument();
    expect(botao('Tirar Zagueirinho do banco')).toBeInTheDocument();
    // Reserva de luxo (#33): marca e desmarca com o mesmo botão.
    await user.click(botao('Marcar Zagueirinho como reserva de luxo'));
    expect(botao('Desmarcar Zagueirinho como reserva de luxo')).toHaveAttribute(
      'aria-pressed',
      'true',
    );
    // O reserva não entra no custo.
    await user.click(botao('Salvar time'));
    expect(await screen.findByText('Time salvo para a rodada 1.')).toBeInTheDocument();
    expect(corpoDoPut(fetchMock, ESCALACAO)).toEqual({
      esquema: '4-3-3',
      atletas: TIME_COMPLETO.map((a) => a.id),
      capitao: 9,
      reservas: [20],
      reservaLuxo: 20,
    });
  }, 20_000);

  it('o mercado aberto por uma vaga vem filtrado pela posição', async () => {
    const user = userEvent.setup();
    mockLogado('USER', rotasDoJogo());
    renderRoute('/escalacao');

    await user.click(await acharBotao('Escolher TEC'));
    expect(await screen.findByText('TEC 12')).toBeInTheDocument();
    expect(screen.queryByText('GOL 1')).not.toBeInTheDocument();
    expect(botao('TEC 0/1')).toHaveAttribute('aria-pressed', 'true');

    await user.click(botao('Todos'));
    expect(await screen.findByText('GOL 1')).toBeInTheDocument();
  });

  it('mostra antes do toque por que o atleta não pode ser escalado', async () => {
    const user = userEvent.setup();
    const semTecnicoNemAtaque = TIME_COMPLETO.filter((a) => a.id < 11); // custa 80
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(semTecnicoNemAtaque, 9),
        atletas: [
          ...TIME_COMPLETO,
          atletaMercado(20, 'MEI', { apelido: 'Sobrando' }),
          atletaMercado(21, 'ATA', { apelido: 'Caro', preco: 22.1 }),
          atletaMercado(22, 'ATA', { apelido: 'Machucado', status: 'CONTUNDIDO' }),
        ],
      }),
    });
    renderRoute('/mercado');

    // Por padrão, só prováveis que dá para escalar (#63).
    expect(await acharBotao('Escalar TEC 12')).toBeEnabled();
    expect(screen.queryByText('Sobrando')).not.toBeInTheDocument();
    expect(screen.queryByText('Caro')).not.toBeInTheDocument();
    expect(screen.queryByText('Machucado')).not.toBeInTheDocument();
    await user.click(botao('Mostrar todos'));
    await user.selectOptions(screen.getByLabelText('Status'), '');

    expect(await acharBotao('Escalar Sobrando')).toBeDisabled();
    expect(card('Sobrando')).toHaveTextContent('Posição completa no 4-3-3');
    expect(botao('Escalar Caro')).toBeDisabled();
    expect(card('Caro')).toHaveTextContent('Faltam C$ 2,10');
    expect(botao('Escalar Machucado')).toBeEnabled();
    expect(card('Machucado')).toHaveTextContent('pontua 0 se não jogar');
    expect(botao('Escalar TEC 12')).toBeEnabled();
    expect(botao('Tirar GOL 1')).toBeEnabled();
  });

  it('mercado abre só com prováveis que dá para escalar; tirar alguém libera quem passa a caber', async () => {
    const user = userEvent.setup();
    const semAta11 = TIME_COMPLETO.filter((a) => a.id !== 11); // custa 88: saldo 12
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(semAta11, 9),
        atletas: [
          ...TIME_COMPLETO,
          atletaMercado(20, 'ATA', { apelido: 'Caro', preco: 19 }),
          atletaMercado(21, 'ATA', { apelido: 'Duvidoso', status: 'DUVIDA' }),
        ],
      }),
    });
    renderRoute('/mercado');

    expect(await screen.findByLabelText('Status')).toHaveValue('PROVAVEL');
    expect(screen.getByText(/^Filtros e ordenação/)).toHaveTextContent('Filtros e ordenação (1)');
    expect(await acharBotao('Escalar ATA 11')).toBeEnabled();
    expect(screen.queryByText('Caro')).not.toBeInTheDocument();
    expect(screen.queryByText('Duvidoso')).not.toBeInTheDocument();
    // Quem já está no time continua na lista, para sair pelo "−".
    expect(botao('Tirar ATA 10')).toBeEnabled();

    // "Mostrar todos" desliga o filtro de escaláveis, e dá para religar.
    await user.click(botao('Mostrar todos'));
    expect(botao('Escalar Caro')).toBeDisabled();
    await user.click(botao('Mostrar só quem posso escalar'));
    expect(screen.queryByText('Caro')).not.toBeInTheDocument();

    // Com o ATA 10 fora, o saldo vai a C$ 20 e o Caro (C$ 19) passa a caber: ninguém mais oculto.
    await user.click(botao('Tirar ATA 10'));
    expect(await acharBotao('Escalar Caro')).toBeEnabled();
    expect(screen.queryByRole('button', { name: 'Mostrar todos' })).not.toBeInTheDocument();
  });

  it('time completo: avisa como trocar e os filtros voltam ao padrão na próxima visita', async () => {
    const user = userEvent.setup();
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9),
        atletas: [...TIME_COMPLETO, atletaMercado(20, 'MEI', { apelido: 'Sobrando' })],
      }),
    });
    const { unmount } = renderRoute('/mercado');

    expect(
      await screen.findByText('Seu time está completo. Toque num jogador do campo para trocar.'),
    ).toBeInTheDocument();
    expect(
      screen.getByText('1 atleta que você não pode escalar agora está oculto.'),
    ).toBeInTheDocument();
    await user.click(botao('Mostrar todos'));
    await user.selectOptions(screen.getByLabelText('Status'), '');
    expect(screen.getByText('Sobrando')).toBeInTheDocument();
    unmount();

    renderRoute('/mercado');
    expect(await screen.findByLabelText('Status')).toHaveValue('PROVAVEL');
    expect(await acharBotao('Mostrar todos')).toBeInTheDocument();
    expect(screen.queryByText('Sobrando')).not.toBeInTheDocument();
  });

  it('escalado que virou dúvida continua no mercado padrão, para ser tirado', async () => {
    const user = userEvent.setup();
    const duvida = { ...TIME_COMPLETO[9]!, status: 'DUVIDA' as const };
    const time = TIME_COMPLETO.map((a) => (a.id === duvida.id ? duvida : a));
    mockLogado('USER', { ...rotasDoJogo({ escalacao: escalacaoCom(time, 9), atletas: time }) });
    renderRoute('/mercado');

    await user.click(await acharBotao(`Tirar ${duvida.apelido}`));
    expect(screen.queryByText(duvida.apelido)).not.toBeInTheDocument();
  });

  it('busca respeita o filtro e diz quando só há atletas ocultos', async () => {
    const user = userEvent.setup();
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9),
        atletas: [...TIME_COMPLETO, atletaMercado(20, 'MEI', { apelido: 'Sobrando' })],
      }),
    });
    renderRoute('/mercado');

    await user.type(await screen.findByLabelText('Buscar'), 'sobra');
    expect(
      await screen.findByText('Nenhum atleta que você possa escalar com esses filtros.'),
    ).toBeInTheDocument();
    expect(screen.getByText(/^Filtros e ordenação/)).toHaveTextContent('(2)');
    await user.click(botao('Mostrar todos'));
    expect(botao('Escalar Sobrando')).toBeDisabled();
  });

  it.each(REGRAS.esquemas.map((e) => e.codigo))('mostra as 12 vagas do %s', async (codigo) => {
    const user = userEvent.setup();
    mockLogado('USER', rotasDoJogo());
    renderRoute('/escalacao');

    await user.selectOptions(await acharEsquema(), codigo);
    expect(esquema()).toHaveValue(codigo);
    expect(within(campo()).getAllByRole('button', { name: /^Escolher/ })).toHaveLength(12);
  });

  it('trocar o esquema tira os excedentes; tirar um atleta devolve o saldo', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    expect(await acharEsquema()).toHaveValue('4-3-3');
    await user.selectOptions(esquema(), '4-4-2');
    expect(screen.queryByRole('button', { name: /^Ações de ATA 11/ })).not.toBeInTheDocument();
    expect(within(campo()).getAllByRole('button', { name: 'Escolher MEI' })).toHaveLength(1);
    expect(screen.getByRole('status')).toHaveTextContent('Saiu ATA 11 (ATA)');

    await abrirEscalados(user);
    await user.click(botao('Tirar ATA 10 do time'));
    expect(screen.getByText('Saldo').nextSibling).toHaveTextContent('C$ 20,00');
    expect(screen.getByText(/ainda não foram salvas/)).toBeInTheDocument();
    // Mexeu depois da troca: o Desfazer some.
    expect(screen.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
  });

  it('desfazer a troca de esquema devolve esquema, atletas e capitão', async () => {
    const user = userEvent.setup();
    mockLogado('USER', rotasDoJogo({ escalacao: escalacaoCom(TIME_COMPLETO, 11) }));
    renderRoute('/escalacao');

    await user.selectOptions(await acharEsquema(), '5-4-1');
    // 5-4-1 tem só 1 ATA: saem o ATA 10 e o capitão ATA 11.
    expect(screen.getByRole('status')).toHaveTextContent('Saíram ATA 10 (ATA) e ATA 11 (ATA)');
    expect(screen.queryByRole('button', { name: /^Ações de ATA 11/ })).not.toBeInTheDocument();

    await user.click(botao('Desfazer'));
    expect(esquema()).toHaveValue('4-3-3');
    expect(botao('Ações de ATA 11 (capitão)')).toBeInTheDocument();
    expect(botao('Ações de ATA 10')).toBeInTheDocument();
    expect(screen.queryByText('Saíram ATA 10 (ATA) e ATA 11 (ATA)')).not.toBeInTheDocument();
    // Voltou à escalação salva: nada a salvar.
    expect(screen.queryByText(/ainda não foram salvas/)).not.toBeInTheDocument();
  });

  it('trocar para um esquema que não tira ninguém não mostra aviso', async () => {
    const user = userEvent.setup();
    mockLogado(
      'USER',
      rotasDoJogo({
        escalacao: escalacaoCom(
          TIME_COMPLETO.filter((a) => a.posicao !== 'LAT'),
          null,
        ),
      }),
    );
    renderRoute('/escalacao');

    await user.selectOptions(await acharEsquema(), '3-4-3');
    expect(esquema()).toHaveValue('3-4-3');
    expect(screen.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
  });

  it('o card Escalados começa recolhido e mostra quem tem pendência', async () => {
    const user = userEvent.setup();
    const atletas = TIME_COMPLETO.map((a) =>
      a.id === 2 ? { ...a, status: 'SUSPENSO' as const } : a,
    );
    mockLogado('USER', rotasDoJogo({ escalacao: escalacaoCom(atletas, 9), atletas }));
    renderRoute('/escalacao');

    const resumo = await screen.findByText('Escalados (12)');
    const detalhes = resumo.closest('details')!;
    expect(detalhes).not.toHaveAttribute('open');
    expect(within(detalhes).getByText('1 com pendência')).toBeInTheDocument();
    await abrirEscalados(user);
    expect(detalhes).toHaveAttribute('open');
  });

  it('menu do jogador: troca o capitão sem mudar nada ao abrir', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    // Tocar no jogador só abre o menu: o capitão continua o ATA 9.
    await user.click(await acharBotao('Ações de ATA 10'));
    const menu = screen.getByRole('dialog', { name: 'ATA 10' });
    expect(botao('Ações de ATA 9 (capitão)')).toBeInTheDocument();
    expect(within(menu).getByText(/ATA · C\$/)).toBeInTheDocument();

    await user.click(within(menu).getByRole('button', { name: /^Tornar capitão/ }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(botao('Ações de ATA 10 (capitão)')).toBeInTheDocument();
    expect(botao('Ações de ATA 9')).toBeInTheDocument();

    // No capitão, a mesma opção tira a braçadeira.
    await user.click(botao('Ações de ATA 10 (capitão)'));
    await user.click(botao('Tirar braçadeira'));
    expect(botao('Ações de ATA 10')).toBeInTheDocument();
    expect(screen.getByRole('list', { name: 'Pendências' })).toHaveTextContent('Escolha o capitão');
  });

  it('menu do jogador: remover tira o capitão do time e devolve o saldo', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    await user.click(await acharBotao('Ações de ATA 9 (capitão)'));
    await user.click(botao('Remover do time'));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Ações de ATA 9/ })).not.toBeInTheDocument();
    expect(within(campo()).getByRole('button', { name: 'Escolher ATA' })).toBeInTheDocument();
    expect(screen.getByText('Saldo').nextSibling).toHaveTextContent('C$ 12,00');
    expect(screen.getByRole('list', { name: 'Pendências' })).toHaveTextContent('Escolha o capitão');
  });

  it('menu do jogador: trocar abre o mercado da posição e volta ao campo ao escalar', async () => {
    const user = userEvent.setup();
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9),
        atletas: [...TIME_COMPLETO, atletaMercado(20, 'ATA', { apelido: 'Reforço', preco: 11 })],
      }),
    });
    renderRoute('/escalacao');

    await user.click(await acharBotao('Ações de ATA 10'));
    await user.click(botao('Trocar'));

    // Saiu antes de escolher: com o saldo liberado (C$ 12), o Reforço de C$ 11 cabe.
    expect(await acharBotao('ATA 2/3')).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByText('GOL 1')).not.toBeInTheDocument();
    await user.click(botao('Escalar Reforço'));

    await screen.findByRole('heading', { level: 1, name: 'Escalação' });
    expect(within(campo()).getByRole('button', { name: 'Ações de Reforço' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Ações de ATA 10/ })).not.toBeInTheDocument();
  });

  it('mostra o crédito de patrimônio da rodada', async () => {
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9, {
          patrimonio: 110,
          saldo: 14,
          creditos: [{ valor: 10, motivo: 'Patrocínio Empresa XYZ' }],
        }),
      }),
    });
    renderRoute('/escalacao');
    expect(
      await screen.findByText('+C$ 10,00 no patrimônio: Patrocínio Empresa XYZ (rodada 1)'),
    ).toBeInTheDocument();
  });

  it('menu do técnico: sem a opção de capitão', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    await user.click(await acharBotao('Ações de TEC 12'));
    const menu = screen.getByRole('dialog', { name: 'TEC 12' });
    expect(within(menu).queryByRole('button', { name: /capitão|braçadeira/ })).toBeNull();
    expect(within(menu).getByRole('button', { name: 'Trocar' })).toBeInTheDocument();
    expect(within(menu).getByRole('button', { name: 'Remover do time' })).toBeInTheDocument();
  });

  it('menu do jogador: fecha com Esc, com o botão e com toque fora, devolvendo o foco', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    const jogador = await acharBotao('Ações de GOL 1');
    await user.click(jogador);
    expect(botao(/^Tornar capitão/)).toHaveFocus();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(jogador).toHaveFocus();

    await user.click(jogador);
    await user.click(botao('Fechar'));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await user.click(jogador);
    await user.click(screen.getByTestId('fundo-menu-atleta'));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(botao('Ações de ATA 9 (capitão)')).toBeInTheDocument();
  });

  it('aponta o atleta repetido da rodada anterior que saiu do mercado', async () => {
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9, { copiada: true }),
        atletas: TIME_COMPLETO.slice(1),
      }),
    });
    renderRoute('/escalacao');

    expect(await screen.findByRole('list', { name: 'Pendências' })).toHaveTextContent(
      'GOL 1 não está à venda no mercado da rodada',
    );
    expect(botao('Ações de GOL 1 (com erro)')).toBeInTheDocument();
    expect(botao('Salvar time')).toBeDisabled();
  });

  it('422: mostra os erros do backend no atleta e na vaga, até a próxima alteração', async () => {
    const user = userEvent.setup();
    const mensagem = 'ATA 10 está suspenso e não pode ser escalado';
    mockLogado('USER', {
      ...COMPLETO,
      [`PUT ${ESCALACAO}`]: {
        status: 422,
        body: {
          codigo: 'ESCALACAO_INVALIDA',
          detail: 'A escalação tem 2 problemas',
          erros: [
            { codigo: 'ATLETA_INDISPONIVEL', vaga: 'ATA', atletaId: 10, mensagem },
            { codigo: 'ESQUEMA_POSICAO', vaga: 'ZAG', atletaId: null, mensagem: 'Falta ZAG' },
          ],
        },
      },
    });
    renderRoute('/escalacao');

    await user.click(await acharBotao('Salvar time'));
    expect(await screen.findByRole('alert')).toHaveTextContent('A escalação tem 2 problemas');
    expect(botao('Ações de ATA 10 (com erro)')).toBeInTheDocument();
    expect(screen.getAllByText(mensagem)).toHaveLength(2); // nas pendências e no atleta
    // O menu do atleta com erro mostra o motivo.
    await user.click(botao('Ações de ATA 10 (com erro)'));
    expect(within(screen.getByRole('dialog')).getByText(mensagem)).toBeInTheDocument();
    await user.keyboard('{Escape}');
    expect(screen.getByText('Falta ZAG')).toBeInTheDocument();
    expect(botao('Salvar time')).toBeEnabled();

    await user.click(botao('Tirar ATA 10 do time'));
    expect(screen.queryByText(mensagem)).not.toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  });

  it('423: o mercado fechou no meio e a tela vira somente leitura', async () => {
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');
    await acharBotao('Salvar time');

    mockLogado('USER', {
      ...rotasDoJogo({ escalacao: escalacaoCom(TIME_COMPLETO, 9), status: STATUS_FECHADO }),
      [`PUT ${ESCALACAO}`]: {
        status: 423,
        body: { codigo: 'MERCADO_FECHADO', detail: 'O mercado da rodada 1 está fechado' },
      },
    });
    await user.click(botao('Salvar time'));

    expect(await screen.findByText(/Mercado fechado/)).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('O mercado da rodada 1 está fechado');
    expect(screen.queryByRole('button', { name: 'Salvar time' })).not.toBeInTheDocument();
  });

  it('com o mercado fechado, campo e mercado são somente leitura', async () => {
    mockLogado('USER', {
      ...rotasDoJogo({
        escalacao: escalacaoCom(TIME_COMPLETO, 9, { mercadoAberto: false }),
        status: STATUS_FECHADO,
      }),
    });
    const { unmount } = renderRoute('/escalacao');
    expect(await screen.findByText(/Mercado fechado/)).toBeInTheDocument();
    expect(
      within(await screen.findByRole('group', { name: 'Campo' })).queryByRole('button'),
    ).toBeNull();
    expect(esquema()).toBeDisabled();
    expect(esquema()).toHaveValue('4-3-3');
    expect(screen.queryByRole('button', { name: /Salvar|Limpar|Tirar/ })).not.toBeInTheDocument();
    unmount();

    renderRoute('/mercado');
    expect(await screen.findByText('GOL 1')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^(Escalar|Tirar)/ })).not.toBeInTheDocument();
  });

  it('a contagem usa o relógio do servidor e trava a tela ao zerar', async () => {
    // Faltam 300 ms pelo servidor, embora o relógio deste aparelho esteja noutra data.
    const rotas = rotasDoJogo({
      escalacao: escalacaoCom(TIME_COMPLETO, 9),
      status: { ...STATUS_ABERTO, agora: '2027-01-27T22:28:59.700Z' },
    });
    mockLogado('USER', rotas);
    renderRoute('/escalacao');
    expect(await screen.findByRole('timer')).toHaveTextContent(/Fecha em 00h 00m 00s/);

    expect(await screen.findByText(/Mercado fechado/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Salvar time' })).not.toBeInTheDocument();
  });

  it('erro ao carregar: oferece tentar de novo', async () => {
    const user = userEvent.setup();
    mockLogado('USER', { ...COMPLETO, '/api/regras': { status: 500 } });
    renderRoute('/escalacao');
    const tentar = await acharBotao('Tentar de novo');

    mockLogado('USER', COMPLETO);
    await user.click(tentar);
    expect(await acharBotao('Salvar time')).toBeInTheDocument();
  });
});

describe('montagem na web', () => {
  it('campo e mercado lado a lado: a vaga filtra o mercado e o saldo da barra acompanha', async () => {
    mockViewport(1366);
    const user = userEvent.setup();
    mockLogado('USER', rotasDoJogo());
    renderRoute('/escalacao');

    await user.click(await acharBotao('Escolher GOL'));
    const mercado = screen.getByRole('region', { name: 'Mercado' });
    expect(within(mercado).getAllByRole('row')).toHaveLength(2); // cabeçalho + GOL 1
    await user.click(await acharBotao('Escalar GOL 1'));

    expect(within(campo()).getByRole('button', { name: 'Ações de GOL 1' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Escalação' })).toBeInTheDocument();
    await waitFor(() =>
      expect(within(screen.getByRole('complementary')).getByText('C$ 92,00')).toBeInTheDocument(),
    );
  });

  it('o menu do jogador abre como popover junto dele', async () => {
    mockViewport(1366);
    const user = userEvent.setup();
    mockLogado('USER', COMPLETO);
    renderRoute('/escalacao');

    await user.click(await acharBotao('Ações de ATA 10'));
    const menu = screen.getByRole('dialog', { name: 'ATA 10' });
    expect(menu.style.left).not.toBe('');
    await user.click(within(menu).getByRole('button', { name: /^Tornar capitão/ }));
    expect(botao('Ações de ATA 10 (capitão)')).toBeInTheDocument();
  });
});
