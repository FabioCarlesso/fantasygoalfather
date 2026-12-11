import type { AtletaMercado, StatusMercado } from '../api/mercado';
import type { Posicao, Regras } from '../api/regras';
import type { AtletaEscalado, Escalacao, Time } from '../api/times';

/** Esquemas de docs/REGRAS.md: LAT, ZAG, MEI e ATA (sempre 1 GOL e 1 TEC). */
const ESQUEMAS: Record<string, [number, number, number, number]> = {
  '3-4-3': [0, 3, 4, 3],
  '3-5-2': [0, 3, 5, 2],
  '4-3-3': [2, 2, 3, 3],
  '4-4-2': [2, 2, 4, 2],
  '4-5-1': [2, 2, 5, 1],
  '5-3-2': [2, 3, 3, 2],
  '5-4-1': [2, 3, 4, 1],
};

export const REGRAS: Regras = {
  temporada: 2027,
  config: {
    multiplicadorCapitao: 1.5,
    cartoletasIniciais: 100,
    minutosMinimosSg: 1,
    minutosFechamentoMercado: 1,
    partidaForaDaJanela: 'INVALIDA',
    bloquearIndisponivel: false,
    amarelosParaSuspensao: 3,
    reservas: true,
    reservaLuxo: true,
    valorizacao: {
      k: 0.22,
      limiar: 0.52,
      rodadasIniciais: 3,
      janelaMedia: 3,
      pesoMedia: 0.5,
      variacaoMaxima: 4.5,
      precoMinimo: 1,
    },
  },
  scouts: [],
  esquemas: Object.entries(ESQUEMAS).map(([codigo, [LAT, ZAG, MEI, ATA]]) => ({
    codigo,
    vagas: { GOL: 1, LAT, ZAG, MEI, ATA, TEC: 1 },
  })),
};

export const TIME: Time = {
  id: 10,
  nome: 'Timão NUTS',
  escudo: null,
  temporada: 2027,
  patrimonio: 100,
};

/** Resposta de quem ainda não criou o time. */
export const SEM_TIME = {
  status: 404,
  body: { codigo: 'TIME_INEXISTENTE', detail: 'Você ainda não criou seu time' },
};

export const STATUS_ABERTO: StatusMercado = {
  temporada: 2027,
  rodada: 1,
  status: 'ABERTO',
  aberto: true,
  fechamentoMercado: '2027-01-27T22:29:00Z',
  fechamentoCalculado: true,
  agora: '2027-01-26T18:17:00Z',
};

export const STATUS_FECHADO: StatusMercado = {
  ...STATUS_ABERTO,
  status: 'FECHADO',
  aberto: false,
};

const CLUBE = { id: 1, nome: 'Flamengo', abreviacao: 'FLA', escudoUrl: null };

export function atletaMercado(
  id: number,
  posicao: Posicao,
  extra: Partial<AtletaMercado> = {},
): AtletaMercado {
  const apelido = extra.apelido ?? `${posicao} ${id}`;
  return {
    id,
    nome: apelido,
    apelido,
    fotoUrl: null,
    posicao,
    clube: CLUBE,
    status: 'PROVAVEL',
    statusOrigem: 'AUTOMATICO',
    preco: 8,
    variacao: 0,
    media: 5,
    jogos: 10,
    ultimaPontuacao: null,
    confronto: null,
    ...extra,
  };
}

/** Um 4-3-3 completo de C$ 96,00 (o técnico é o 12), na ordem GOL, LAT, ZAG, MEI, ATA, TEC. */
export const TIME_COMPLETO: AtletaMercado[] = (
  ['GOL', 'LAT', 'LAT', 'ZAG', 'ZAG', 'MEI', 'MEI', 'MEI', 'ATA', 'ATA', 'ATA', 'TEC'] as const
).map((posicao, i) => atletaMercado(i + 1, posicao));

export function escalado(
  { id, apelido, posicao, clube, status, preco }: AtletaMercado,
  extra: Partial<AtletaEscalado> = {},
): AtletaEscalado {
  return {
    id,
    apelido,
    posicao,
    clube,
    status,
    fotoUrl: null,
    precoCompra: preco,
    pontos: null,
    capitao: false,
    ...extra,
  };
}

export const SEM_ESCALACAO: Escalacao = {
  temporada: 2027,
  rodada: 1,
  statusRodada: 'ABERTO',
  mercadoAberto: true,
  time: { id: TIME.id, nome: TIME.nome, escudo: null },
  esquema: null,
  capitaoId: null,
  copiada: false,
  atualizadaEm: null,
  patrimonio: 100,
  custo: 0,
  saldo: 100,
  pontos: null,
  atletas: [],
  avisos: [],
  reservas: [],
};

export function escalacaoCom(
  atletas: AtletaMercado[],
  capitaoId: number | null,
  extra: Partial<Escalacao> = {},
): Escalacao {
  const custo = atletas.reduce((total, a) => total + a.preco, 0);
  return {
    ...SEM_ESCALACAO,
    esquema: '4-3-3',
    capitaoId,
    atletas: atletas.map((a) => escalado(a, { capitao: a.id === capitaoId })),
    custo,
    saldo: 100 - custo,
    ...extra,
  };
}

export function paginaMercado(atletas: AtletaMercado[]) {
  return { content: atletas, page: { totalPages: 1 } };
}

/** Rotas do jogo para `mockLogado`: time criado, mercado aberto e nada escalado. */
export function rotasDoJogo({
  escalacao = SEM_ESCALACAO,
  status = STATUS_ABERTO,
  atletas = TIME_COMPLETO,
}: { escalacao?: Escalacao; status?: StatusMercado; atletas?: AtletaMercado[] } = {}): Record<
  string,
  { status?: number; body?: unknown }
> {
  return {
    '/api/regras': { body: REGRAS },
    '/api/times/meu': { body: TIME },
    '/api/times/meu/escalacao': { body: escalacao },
    '/api/mercado': { body: paginaMercado(atletas) },
    '/api/mercado/status': { body: status },
  };
}
