import { describe, expect, it } from 'vitest';
import type { Posicao } from '../api/regras';
import { REGRAS, TIME_COMPLETO } from '../test/jogo';
import { atletaDoMercado, candidato } from './rascunho';
import { bloqueioParaEscalar, validar, type Candidato, type Pedido } from './validador';

const VAGAS = REGRAS.esquemas.find((e) => e.codigo === '4-3-3')!.vagas;
const ATLETAS = new Map(TIME_COMPLETO.map((a) => [a.id, candidato(atletaDoMercado(a))]));
const PEDIDO: Pedido = {
  esquema: '4-3-3',
  vagas: VAGAS,
  atletaIds: TIME_COMPLETO.map((a) => a.id),
  capitaoId: 9,
};

function novo(id: number, posicao: Posicao, extra: Partial<Candidato> = {}): Candidato {
  return {
    id,
    apelido: `Novo ${id}`,
    posicao,
    temClube: true,
    status: 'PROVAVEL',
    preco: 5,
    ...extra,
  };
}

function com(...extras: Candidato[]) {
  const mapa = new Map(ATLETAS);
  for (const a of extras) mapa.set(a.id, a);
  return mapa;
}

/** Códigos, vagas, atletas e mensagens dos erros. Os textos são os do ValidadorEscalacao.java. */
function erros(pedido: Partial<Pedido>, atletas = ATLETAS, patrimonio = 100, bloquear = false) {
  return validar({ ...PEDIDO, ...pedido }, atletas, patrimonio, bloquear).erros.map((e) => [
    e.codigo,
    e.vaga,
    e.atletaId,
    e.mensagem,
  ]);
}

describe('validar', () => {
  it('aceita um time completo dentro do patrimônio', () => {
    expect(validar(PEDIDO, ATLETAS, 100, false)).toEqual({ erros: [], avisos: [], custo: 96 });
  });

  it.each([
    [
      'esquema que não existe',
      { esquema: '2-2-2', vagas: null },
      ['ESQUEMA_INVALIDO', null, null, 'Esquema 2-2-2 não existe'],
    ],
    [
      'atleta repetido',
      { atletaIds: [...PEDIDO.atletaIds, 9] },
      ['ATLETA_REPETIDO', 'ATA', 9, 'ATA 9 foi escalado mais de uma vez'],
    ],
    [
      'atleta inexistente',
      { atletaIds: [...PEDIDO.atletaIds, 99] },
      ['ATLETA_INEXISTENTE', null, 99, 'Atleta 99 não existe'],
    ],
    [
      'vaga faltando',
      { atletaIds: PEDIDO.atletaIds.filter((id) => id !== 11) },
      ['ESQUEMA_POSICAO', 'ATA', null, 'O esquema 4-3-3 tem 3 vaga(s) de ATA; falta(m) 1'],
    ],
    [
      'sem técnico',
      { atletaIds: PEDIDO.atletaIds.filter((id) => id !== 12) },
      ['TECNICO_UNICO', 'TEC', null, 'A escalação deve ter exatamente 1 técnico'],
    ],
    ['sem capitão', { capitaoId: null }, ['CAPITAO_AUSENTE', null, null, 'Escolha o capitão']],
    [
      'capitão fora do time',
      { capitaoId: 99 },
      ['CAPITAO_FORA_DO_TIME', null, 99, 'O capitão precisa ser um dos titulares escalados'],
    ],
    [
      'técnico capitão',
      { capitaoId: 12 },
      ['CAPITAO_TECNICO', 'TEC', 12, 'O técnico não pode ser capitão'],
    ],
  ])('%s', (_, pedido, esperado) => {
    expect(erros(pedido)).toEqual([esperado]);
  });

  it('marca os últimos escalados da posição como excedentes', () => {
    const ids = [...PEDIDO.atletaIds, 20, 21];
    const atletas = com(novo(20, 'ATA', { preco: 1 }), novo(21, 'TEC', { preco: 1 }));
    expect(erros({ atletaIds: ids }, atletas)).toEqual([
      ['ESQUEMA_POSICAO', 'ATA', 20, 'O esquema 4-3-3 tem 3 vaga(s) de ATA; Novo 20 sobra'],
      ['TECNICO_UNICO', 'TEC', 21, 'A escalação deve ter exatamente 1 técnico; Novo 21 sobra'],
    ]);
  });

  it('atleta sem clube e sem preço', () => {
    expect(erros({}, com(novo(9, 'ATA', { temClube: false, preco: null })))).toEqual([
      ['ATLETA_SEM_CLUBE', 'ATA', 9, 'Novo 9 está sem clube na Série A'],
      ['ATLETA_SEM_PRECO', 'ATA', 9, 'Novo 9 não está à venda no mercado da rodada'],
    ]);
  });

  it('indisponível é aviso ou, se a temporada bloquear, erro', () => {
    const atletas = com(novo(9, 'ATA', { status: 'SUSPENSO' }));
    expect(validar(PEDIDO, atletas, 100, false)).toMatchObject({
      erros: [],
      avisos: [{ atletaId: 9, mensagem: 'Novo 9 está suspenso: pontua 0 se não jogar' }],
    });
    expect(erros({}, atletas, 100, true)).toEqual([
      ['ATLETA_INDISPONIVEL', 'ATA', 9, 'Novo 9 está suspenso e não pode ser escalado'],
    ]);
  });

  it('custo acima do patrimônio, sem erro de ponto flutuante no limite', () => {
    expect(erros({}, ATLETAS, 95.5)).toEqual([
      ['PATRIMONIO_INSUFICIENTE', null, null, 'O time custa C$ 96.00 e o patrimônio é C$ 95.50'],
    ]);
    const quebrados = new Map(
      [...ATLETAS.values()].map((a) => [a.id, { ...a, preco: a.id <= 3 ? 0.1 : 1 }]),
    );
    expect(erros({}, quebrados, 9.3)).toEqual([]);
  });
});

describe('bloqueioParaEscalar', () => {
  const semAtaque = {
    ...PEDIDO,
    atletaIds: PEDIDO.atletaIds.filter((id) => id !== 11),
  };

  it('libera quem cabe na vaga e no saldo', () => {
    expect(bloqueioParaEscalar(novo(20, 'ATA'), semAtaque, ATLETAS, 100, false)).toBeNull();
  });

  it.each([
    ['posição completa', novo(20, 'MEI'), 'ESQUEMA_POSICAO'],
    ['já tem técnico', novo(20, 'TEC'), 'TECNICO_UNICO'],
    ['caro demais', novo(20, 'ATA', { preco: 12.01 }), 'PATRIMONIO_INSUFICIENTE'],
    ['indisponível', novo(20, 'ATA', { status: 'NULO' }), 'ATLETA_INDISPONIVEL'],
    ['sem clube', novo(20, 'ATA', { temClube: false }), 'ATLETA_SEM_CLUBE'],
  ])('%s: o mesmo erro que a validação daria', (_, atleta, codigo) => {
    expect(bloqueioParaEscalar(atleta, semAtaque, ATLETAS, 100, true)?.codigo).toBe(codigo);
  });
});
