import { queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';
import type { StatusRodada } from './mercado';
import type { Posicao } from './regras';
import type { Time } from './times';

export type CriterioDesempate = 'MAIOR_PONTUACAO' | 'PATRIMONIO';
export type TipoLiga = 'PONTOS_CORRIDOS' | 'MATA_MATA';
export type Chaveamento = 'ALEATORIO' | 'RANKING';
/** Desempate do confronto do mata-mata; no fim, passa o melhor cabeça de chave. */
export type CriterioMataMata = 'PONTOS_TEMPORADA' | 'MAIOR_PONTUACAO' | 'PATRIMONIO';

/** Opções do mata-mata (#29). */
export interface OpcoesMataMata {
  vagas: number;
  rodadaInicial: number;
  chaveamento: Chaveamento;
  desempate: CriterioMataMata[];
  /** Chave sorteada: membros e opções ficam travados. */
  sorteado: boolean;
}

export interface Liga {
  id: number;
  nome: string;
  tipo: TipoLiga;
  desempate: CriterioDesempate[];
  /** Quantos participantes. */
  membros: number;
  /** Nulo (ou ausente, backend anterior) na liga de pontos corridos. */
  mataMata?: OpcoesMataMata | null;
  /** Pontos corridos: mostra o ranking de cada mês (#28). */
  premiacaoMensal?: boolean;
}

/** Período de premiação (#28). */
export type TipoPeriodo = 'TURNO' | 'MES';
/** FUTURO: nenhuma rodada encerrada; EM_ANDAMENTO: pódio parcial; ENCERRADO: vencedores. */
export type StatusPeriodo = 'FUTURO' | 'EM_ANDAMENTO' | 'ENCERRADO';

export interface Podio {
  posicao: number;
  usuarioId: number;
  participante: string;
  timeId: number | null;
  time: string | null;
  pontos: number;
  eu: boolean;
}

/** Turno (rodadas 1–19, 20–38) ou mês (a rodada entra no mês do 1º jogo). */
export interface Periodo {
  tipo: TipoPeriodo;
  /** Para pedir o ranking: TURNO-1, MES-2026-05... */
  codigo: string;
  nome: string;
  rodadas: number[];
  /** Quantas rodadas do período já foram consolidadas. */
  encerradas: number;
  status: StatusPeriodo;
  /** 3 primeiros: vencedores se encerrado, parcial se em andamento, vazio se futuro. */
  podio: Podio[];
}

export interface LinhaRanking {
  usuarioId: number;
  participante: string;
  /** Nulo se o participante ainda não criou o time. */
  timeId: number | null;
  time: string | null;
  eu: boolean;
  /** Tem escalação na rodada de referência. */
  escalou: boolean;
  posicaoGeral: number;
  /** Posições ganhas (positivo) ou perdidas desde a rodada anterior; nulo na primeira. */
  variacaoGeral: number | null;
  pontosGeral: number;
  posicaoRodada: number;
  variacaoRodada: number | null;
  pontosRodada: number;
  maiorPontuacao: number;
  patrimonio: number | null;
}

/** Classificação da liga. `linhas` vem na ordem do geral. */
export interface Ranking {
  liga: Liga;
  temporada: number;
  /** Nulo se nenhuma rodada foi consolidada. */
  rodada: number | null;
  /** Rodadas consolidadas da temporada (ou do período). */
  rodadas: number[];
  linhas: LinhaRanking[];
  /** Turno ou mês pedido: o geral soma só as rodadas dele. */
  periodo?: Periodo | null;
}

export interface Destaques {
  temporada: number;
  rodada: number | null;
  status: StatusRodada | null;
  mito: {
    usuarioId: number;
    participante: string;
    timeId: number;
    time: string;
    pontos: number;
  } | null;
  maiorPontuador: {
    atletaId: number;
    apelido: string;
    posicao: Posicao;
    clube: string | null;
    pontos: number;
  } | null;
  timesEscalados: number;
  maisEscalados: {
    atletaId: number;
    apelido: string;
    posicao: Posicao;
    clube: string | null;
    times: number;
  }[];
}

export interface Convite {
  ligaId: number;
  nome: string;
  tipo?: TipoLiga;
  membros: number;
  /** Mata-mata: limite de membros (entra quem aceitar primeiro); nulo sem limite. */
  vagas?: number | null;
  jaSouMembro: boolean;
}

/** Um lado do confronto do mata-mata. */
export interface LadoMataMata {
  usuarioId: number;
  participante: string;
  timeId: number | null;
  time: string | null;
  /** 1 = melhor cabeça de chave. */
  semente: number;
  /** Nulo até a rodada da fase ser consolidada. */
  pontos: number | null;
  /** Escalou na rodada (só informado depois de consolidada). */
  escalou: boolean;
  eu: boolean;
}

export type MotivoVitoria = 'PONTOS' | 'NAO_ESCALOU' | 'DESEMPATE' | 'CABECA_DE_CHAVE';

export interface ConfrontoMataMata {
  numero: number;
  /** Nulo enquanto depende do vencedor da fase anterior. */
  a: LadoMataMata | null;
  b: LadoMataMata | null;
  /** Usuário que passou; nulo até a rodada ser consolidada. */
  vencedor: number | null;
  motivo: MotivoVitoria | null;
  criterio: CriterioMataMata | null;
}

export interface FaseMataMata {
  numero: number;
  rodada: number;
  /** Nulo se a rodada ainda não está no calendário. */
  status: StatusRodada | null;
  confrontos: ConfrontoMataMata[];
}

/** Chave do mata-mata: antes do sorteio, os inscritos; depois, as fases. */
export interface MataMata {
  liga: Liga;
  temporada: number | null;
  sorteado: boolean;
  inscritos: { usuarioId: number; participante: string; time: string | null; eu: boolean }[];
  fases: FaseMataMata[];
  campeao: LadoMataMata | null;
}

/** Liga no painel do ADMIN. */
export interface LigaAdmin extends Liga {
  conviteAtivo: boolean;
  conviteCriadoEm: string | null;
}

export interface Membro {
  usuarioId: number;
  nome: string;
  timeId: number | null;
  time: string | null;
  entrouEm: string;
}

/** Raiz das chaves: invalide-a depois de entrar numa liga ou mudá-la. */
export const LIGAS_KEY = ['ligas'] as const;

/** Minhas ligas, a principal primeiro. */
export const minhasLigasQuery = queryOptions({
  queryKey: LIGAS_KEY,
  queryFn: ({ signal }) => apiFetch<Liga[]>('/api/ligas', { signal }),
});

/**
 * Classificação depois da rodada (sem ela, a última consolidada). Com `periodo` (TURNO-1, MES-2026-05...), o geral
 * soma só as rodadas do turno ou do mês.
 */
export function rankingQuery(ligaId: number, rodada?: number, periodo?: string) {
  const params = new URLSearchParams();
  if (rodada) params.set('rodada', String(rodada));
  if (periodo) params.set('periodo', periodo);
  const query = params.toString() ? `?${params.toString()}` : '';
  return queryOptions({
    queryKey: [...LIGAS_KEY, ligaId, 'ranking', rodada ?? 'ultima', periodo ?? 'temporada'],
    queryFn: ({ signal }) => apiFetch<Ranking>(`/api/ligas/${ligaId}/ranking${query}`, { signal }),
  });
}

/** Turnos e (com a premiação mensal) meses da liga, com o pódio de cada um. */
export function periodosQuery(ligaId: number) {
  return queryOptions({
    queryKey: [...LIGAS_KEY, ligaId, 'periodos'],
    queryFn: ({ signal }) => apiFetch<Periodo[]>(`/api/ligas/${ligaId}/periodos`, { signal }),
  });
}

/** Destaques da rodada (sem ela, a última consolidada). */
export function destaquesQuery(ligaId: number, rodada?: number) {
  const query = rodada ? `?rodada=${rodada}` : '';
  return queryOptions({
    queryKey: [...LIGAS_KEY, ligaId, 'destaques', rodada ?? 'ultima'],
    queryFn: ({ signal }) =>
      apiFetch<Destaques>(`/api/ligas/${ligaId}/destaques${query}`, { signal }),
  });
}

/** Chave do mata-mata da liga. */
export function mataMataQuery(ligaId: number) {
  return queryOptions({
    queryKey: [...LIGAS_KEY, ligaId, 'mata-mata'],
    queryFn: ({ signal }) => apiFetch<MataMata>(`/api/ligas/${ligaId}/mata-mata`, { signal }),
  });
}

/** Liga de um link de convite (404 se o link não vale mais). */
export function conviteQuery(token: string) {
  return queryOptions({
    queryKey: [...LIGAS_KEY, 'convite', token],
    queryFn: ({ signal }) =>
      apiFetch<Convite>(`/api/ligas/convites/${encodeURIComponent(token)}`, { signal }),
    retry: false,
  });
}

export function entrarPeloConvite(token: string): Promise<Liga> {
  return apiFetch<Liga>(`/api/ligas/convites/${encodeURIComponent(token)}/entrar`, {
    method: 'POST',
  });
}

/** Time de qualquer participante, com o patrimônio. */
export function timeQuery(id: number) {
  return queryOptions({
    queryKey: ['times', id],
    queryFn: ({ signal }) => apiFetch<Time>(`/api/times/${id}`, { signal }),
  });
}

// ---------------------------------------------------------------- ADMIN

const ADMIN = '/api/admin/ligas';

export const ligasAdminQuery = queryOptions({
  queryKey: [...LIGAS_KEY, 'admin'],
  queryFn: ({ signal }) => apiFetch<LigaAdmin[]>(ADMIN, { signal }),
});

export function membrosQuery(ligaId: number) {
  return queryOptions({
    queryKey: [...LIGAS_KEY, 'admin', ligaId, 'membros'],
    queryFn: ({ signal }) => apiFetch<Membro[]>(`${ADMIN}/${ligaId}/membros`, { signal }),
  });
}

export interface DadosLiga {
  nome: string;
  desempate: CriterioDesempate[];
  /** Só ao criar; ausente: pontos corridos. */
  tipo?: TipoLiga;
  vagas?: number;
  rodadaInicial?: number;
  chaveamento?: Chaveamento;
  desempateMataMata?: CriterioMataMata[];
  /** Pontos corridos: ranking de cada mês. */
  premiacaoMensal?: boolean;
}

export function criarLiga(dados: DadosLiga): Promise<LigaAdmin> {
  return apiFetch<LigaAdmin>(ADMIN, { method: 'POST', json: dados });
}

export function editarLiga(id: number, dados: DadosLiga): Promise<LigaAdmin> {
  return apiFetch<LigaAdmin>(`${ADMIN}/${id}`, { method: 'PUT', json: dados });
}

/** Gera o link de convite; o anterior deixa de valer. O link só aparece nesta resposta. */
export function gerarConvite(id: number): Promise<{ url: string }> {
  return apiFetch<{ url: string }>(`${ADMIN}/${id}/convite`, { method: 'POST' });
}

export function revogarConvite(id: number): Promise<void> {
  return apiFetch<void>(`${ADMIN}/${id}/convite`, { method: 'DELETE' });
}

export function adicionarMembro(id: number, usuarioId: number): Promise<Membro[]> {
  return apiFetch<Membro[]>(`${ADMIN}/${id}/membros`, { method: 'POST', json: { usuarioId } });
}

export function removerMembro(id: number, usuarioId: number): Promise<void> {
  return apiFetch<void>(`${ADMIN}/${id}/membros/${usuarioId}`, { method: 'DELETE' });
}

/** Sorteia a chave do mata-mata (só com todas as vagas preenchidas). */
export function sortearMataMata(id: number): Promise<MataMata> {
  return apiFetch<MataMata>(`${ADMIN}/${id}/mata-mata/sorteio`, { method: 'POST' });
}
