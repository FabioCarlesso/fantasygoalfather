import { queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';
import type { Posicao } from './regras';

export type StatusAtleta = 'PROVAVEL' | 'DUVIDA' | 'SUSPENSO' | 'CONTUNDIDO' | 'NULO';

export type StatusRodada = 'ABERTO' | 'FECHADO' | 'EM_APURACAO' | 'CONSOLIDADA';

export interface Clube {
  id: number;
  nome: string;
  abreviacao: string;
  escudoUrl: string | null;
}

/** Atleta no mercado da rodada. */
export interface AtletaMercado {
  id: number;
  nome: string;
  apelido: string;
  fotoUrl: string | null;
  posicao: Posicao;
  clube: Clube | null;
  status: StatusAtleta;
  statusOrigem: 'AUTOMATICO' | 'MANUAL';
  preco: number;
  variacao: number;
  media: number;
  jogos: number;
  /** Nulo se não jogou na rodada anterior ou ainda não houve rodada. */
  ultimaPontuacao: number | null;
  confronto: { adversario: Clube; mandante: boolean; dataHora: string | null } | null;
}

/** Estado do mercado (`GET /api/mercado/status`). */
export interface StatusMercado {
  temporada: number;
  rodada: number;
  status: StatusRodada;
  aberto: boolean;
  fechamentoMercado: string | null;
  fechamentoCalculado: boolean;
  /** Relógio do servidor, para a contagem regressiva. */
  agora: string;
}

export const statusMercadoQuery = queryOptions({
  queryKey: ['mercado', 'status'],
  queryFn: ({ signal }) => apiFetch<StatusMercado>('/api/mercado/status', { signal }),
  refetchInterval: 60_000,
});
