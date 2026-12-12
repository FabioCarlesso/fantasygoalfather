import { describe, expect, it } from 'vitest';
import { atletaMercado, escalacaoCom, REGRAS, TIME_COMPLETO } from '../test/jogo';
import { filtrar, type FiltrosMercado } from './filtros';
import {
  adicionar,
  adicionarReserva,
  alternarLuxo,
  alternarCapitao,
  atletaDoMercado,
  atualizar,
  rascunhoDaEscalacao,
  rascunhoVale,
  remover,
  saidas,
  textoSaidas,
  trocarEsquema,
} from './rascunho';

const COMPLETO = rascunhoDaEscalacao(escalacaoCom(TIME_COMPLETO, 11), '4-3-3');

function ids(rascunho: { atletas: { id: number }[] }) {
  return rascunho.atletas.map((a) => a.id);
}

describe('rascunho', () => {
  it('banco: um reserva por posição, sai quem vira titular e quem o esquema não tem', () => {
    const lat = atletaDoMercado(atletaMercado(40, 'LAT'));
    const outroLat = atletaDoMercado(atletaMercado(41, 'LAT'));
    const comBanco = adicionarReserva(adicionarReserva(COMPLETO, lat), outroLat);
    expect(comBanco.reservas.map((r) => r.id)).toEqual([41]);
    const vagas = REGRAS.esquemas.find((e) => e.codigo === '3-5-2')!.vagas;
    expect(trocarEsquema(comBanco, '3-5-2', vagas).reservas).toEqual([]);
    const semLat = remover(comBanco, 2);
    expect(adicionar(semLat, outroLat).reservas).toEqual([]);
  });

  it('reserva de luxo: só um dos reservas, e sai junto com ele do banco', () => {
    const lat = atletaDoMercado(atletaMercado(40, 'LAT'));
    const outroLat = atletaDoMercado(atletaMercado(41, 'LAT'));
    const zag = atletaDoMercado(atletaMercado(42, 'ZAG'));
    const comBanco = adicionarReserva(adicionarReserva(COMPLETO, lat), zag);
    expect(alternarLuxo(comBanco, 99)).toBe(comBanco);
    const comLuxo = alternarLuxo(comBanco, 40);
    expect(comLuxo.reservaLuxo).toBe(40);
    expect(alternarLuxo(comLuxo, 42).reservaLuxo).toBe(42);
    expect(alternarLuxo(comLuxo, 40).reservaLuxo).toBeNull();
    // Trocar o reserva da posição tira a marca de luxo.
    expect(adicionarReserva(comLuxo, outroLat).reservaLuxo).toBeNull();
    // O mesmo se o esquema não tem mais a posição.
    const vagas = REGRAS.esquemas.find((e) => e.codigo === '3-5-2')!.vagas;
    expect(trocarEsquema(comLuxo, '3-5-2', vagas).reservaLuxo).toBeNull();
    expect(adicionarReserva(comLuxo, atletaDoMercado(atletaMercado(43, 'ZAG'))).reservaLuxo).toBe(
      40,
    );
  });

  it('trocar o esquema tira os excedentes de cada posição e o capitão que sobrou', () => {
    const vagas = (codigo: string) => REGRAS.esquemas.find((e) => e.codigo === codigo)!.vagas;
    const novo = trocarEsquema(COMPLETO, '3-5-2', vagas('3-5-2'));
    // Saem os dois laterais (2 e 3) e o terceiro atacante (11), que era o capitão.
    expect(ids(novo)).toEqual([1, 4, 5, 6, 7, 8, 9, 10, 12]);
    expect(novo).toMatchObject({ esquema: '3-5-2', capitaoId: null });
    // No 4-4-2 o capitão 9 continua.
    const comCapitao = alternarCapitao(COMPLETO, 9);
    expect(trocarEsquema(comCapitao, '4-4-2', vagas('4-4-2')).capitaoId).toBe(9);
  });

  it('alterna o capitão, menos o técnico', () => {
    expect(alternarCapitao(COMPLETO, 9).capitaoId).toBe(9);
    expect(alternarCapitao(COMPLETO, 11).capitaoId).toBeNull();
    expect(alternarCapitao(COMPLETO, 12)).toBe(COMPLETO);
  });

  it('adiciona sem repetir e remove tirando a faixa do capitão', () => {
    expect(adicionar(COMPLETO, atletaDoMercado(TIME_COMPLETO[0]!))).toBe(COMPLETO);
    const sem = remover(COMPLETO, 11);
    expect(sem.capitaoId).toBeNull();
    expect(ids(adicionar(sem, atletaDoMercado(atletaMercado(20, 'ATA'))))).toContain(20);
  });

  it('usa preço e status do mercado atual; quem saiu dele fica sem preço', () => {
    const [goleiro, lateral] = COMPLETO.atletas;
    const atual = atualizar(
      [goleiro!, lateral!, { ...goleiro!, id: 50, clube: null }],
      new Map([[1, atletaMercado(1, 'GOL', { preco: 9.5, status: 'DUVIDA' })]]),
    );
    expect(atual.map((a) => [a.id, a.preco, a.status])).toEqual([
      [1, 9.5, 'DUVIDA'],
      [2, null, 'PROVAVEL'],
      [50, 8, 'PROVAVEL'],
    ]);
  });

  it('só vale para o mesmo time e a mesma rodada', () => {
    const escalacao = escalacaoCom(TIME_COMPLETO, 11);
    expect(rascunhoVale(COMPLETO, escalacao)).toBe(true);
    expect(rascunhoVale(COMPLETO, { ...escalacao, rodada: 2 })).toBe(false);
    expect(rascunhoVale(COMPLETO, { ...escalacao, time: { ...escalacao.time, id: 11 } })).toBe(
      false,
    );
  });
});

describe('filtrar', () => {
  const ATLETAS = [
    atletaMercado(1, 'ATA', { apelido: 'Kaio César', preco: 11, ultimaPontuacao: null }),
    atletaMercado(2, 'ATA', { apelido: 'Pedro', preco: 15, ultimaPontuacao: 4.2 }),
    atletaMercado(3, 'MEI', { apelido: 'Arias', preco: 14, status: 'DUVIDA' }),
  ];
  const TODOS: FiltrosMercado = {
    posicao: null,
    clubeId: null,
    status: null,
    busca: '',
    ordem: 'preco',
    soEscalaveis: false,
  };
  const nomes = (filtros: Partial<FiltrosMercado>) =>
    filtrar(ATLETAS, { ...TODOS, ...filtros }).lista.map((a) => a.apelido);

  it('combina filtros, busca sem acento e ordena', () => {
    expect(nomes({})).toEqual(['Pedro', 'Arias', 'Kaio César']);
    expect(nomes({ posicao: 'ATA', ordem: 'nome' })).toEqual(['Kaio César', 'Pedro']);
    expect(nomes({ busca: 'cesar' })).toEqual(['Kaio César']);
    expect(nomes({ status: 'DUVIDA' })).toEqual(['Arias']);
    expect(nomes({ clubeId: 99 })).toEqual([]);
    expect(nomes({ ordem: 'ultima' })[0]).toBe('Pedro');
  });

  it('só quem pode ser escalado: esconde os bloqueados e conta os ocultos (#63)', () => {
    const caro = (a: { preco: number }) => a.preco > 12;
    const resultado = (filtros: Partial<FiltrosMercado>) =>
      filtrar(ATLETAS, { ...TODOS, soEscalaveis: true, ...filtros }, caro);

    expect(resultado({})).toEqual({ lista: [ATLETAS[0]], ocultos: 2 });
    // Os ocultos contam só quem passaria pelos outros filtros.
    expect(resultado({ posicao: 'ATA' }).ocultos).toBe(1);
    expect(resultado({ status: 'PROVAVEL' })).toEqual({ lista: [ATLETAS[0]], ocultos: 1 });
    // A busca pelo nome respeita o filtro.
    expect(resultado({ busca: 'pedro' })).toEqual({ lista: [], ocultos: 1 });
    // Desligado, ninguém se esconde.
    expect(resultado({ soEscalaveis: false })).toEqual({
      lista: [ATLETAS[1], ATLETAS[2], ATLETAS[0]],
      ocultos: 0,
    });
  });

  it('quem está no time não some pelo status nem pelo bloqueio, só pela posição e pela busca', () => {
    const noTime = (a: { id: number }) => a.id === 3; // Arias, em dúvida
    const todos = () => true;
    const nomesCom = (filtros: Partial<FiltrosMercado>) =>
      filtrar(
        ATLETAS,
        { ...TODOS, status: 'PROVAVEL', soEscalaveis: true, ...filtros },
        todos,
        noTime,
      ).lista.map((a) => a.apelido);

    expect(nomesCom({})).toEqual(['Arias']);
    expect(nomesCom({ posicao: 'ATA' })).toEqual([]);
    expect(nomesCom({ busca: 'pedro' })).toEqual([]);
  });
});

describe('saidas e textoSaidas', () => {
  const vagas = (codigo: string) => REGRAS.esquemas.find((e) => e.codigo === codigo)!.vagas;

  it('lista os titulares e reservas que a troca de esquema tirou', () => {
    const antes = adicionarReserva(COMPLETO, atletaDoMercado(atletaMercado(40, 'LAT')));
    // 3-5-2: sem laterais (titulares e reserva) e com 2 atacantes.
    const { atletas, reservas } = saidas(antes, trocarEsquema(antes, '3-5-2', vagas('3-5-2')));
    expect(atletas.map((a) => a.id)).toEqual([2, 3, 11]);
    expect(reservas.map((r) => r.id)).toEqual([40]);
    expect(textoSaidas(atletas, reservas)).toBe(
      'Saíram LAT 2 (LAT), LAT 3 (LAT), ATA 11 (ATA) e LAT 40 (reserva de LAT)',
    );
    expect(textoSaidas(atletas.slice(2), [])).toBe('Saiu ATA 11 (ATA)');
  });

  it('esquema que comporta todos: ninguém sai', () => {
    // GOL, ZAG, MEI e ATA cabem em qualquer esquema.
    const antes = {
      ...COMPLETO,
      atletas: COMPLETO.atletas.filter((a) => [1, 4, 6, 9].includes(a.id)),
    };
    expect(saidas(antes, trocarEsquema(antes, '5-4-1', vagas('5-4-1')))).toEqual({
      atletas: [],
      reservas: [],
    });
  });
});
