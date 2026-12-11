import { queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';
import type { LinhaRanking } from './ligas';
import type { StatusRodada } from './mercado';
import type { Posicao } from './regras';

export type Situacao =
  'NAO_JOGOU_AINDA' | 'JOGANDO' | 'AGUARDANDO_SCOUTS' | 'JOGOU' | 'NAO_ENTROU' | 'SEM_JOGO';

export interface RodadaParcial {
  temporada: number;
  /** Nulo com o mercado da 1ª rodada aberto: ainda não há o que mostrar. */
  rodada: number | null;
  status: StatusRodada | null;
  /** Os pontos ainda mudam. */
  emAndamento: boolean;
  atualizadoEm: string | null;
}

export interface ScoutParcial {
  codigo: string;
  quantidade: number;
  /** Quantidade × peso. */
  pontos: number;
}

export interface AtletaParcial {
  id: number;
  apelido: string;
  posicao: Posicao;
  clube: string | null;
  partida: {
    mandante: string;
    visitante: string;
    placarMandante: number | null;
    placarVisitante: number | null;
    dataHora: string | null;
    status: string;
  } | null;
  situacao: Situacao;
  foraDaJanela: boolean;
  /** Nulo se ainda não pontuou. */
  pontos: number | null;
  /** Os do capitão já multiplicados. */
  pontosNoTime: number | null;
  capitao: boolean;
  scouts: ScoutParcial[];
}

export interface TimeParcial {
  id: number;
  nome: string;
  esquema: string | null;
  pontos: number;
  /** Atletas com o resultado da rodada já definido. */
  jogaram: number;
  /** Titulares; vazio se o time não escalou. */
  atletas: AtletaParcial[];
  /** Banco de reservas (#55). */
  reservas: AtletaParcial[];
  /** Reservas que já entraram no lugar de titulares; `luxo`: pela regra do reserva de luxo (#33). */
  substituicoes: { saiu: number; entrou: number; luxo?: boolean }[];
}

export interface Parciais {
  rodada: RodadaParcial;
  meuTime: TimeParcial | null;
  liga: { id: number; nome: string; linhas: LinhaRanking[] } | null;
}

export interface ParcialDoTime {
  rodada: RodadaParcial;
  time: TimeParcial | null;
}

/** Com a rodada em andamento os pontos são buscados de novo a cada minuto. */
const INTERVALO = 60_000;

function intervalo(query: { state: { data?: { rodada: RodadaParcial } } }): number | false {
  return query.state.data?.rodada.emAndamento ? INTERVALO : false;
}

/** Meu time e a classificação da liga na rodada em andamento (ou na última consolidada). */
export const parciaisQuery = queryOptions({
  queryKey: ['parciais'],
  queryFn: ({ signal }) => apiFetch<Parciais>('/api/parciais', { signal }),
  refetchInterval: intervalo,
});

/** Parcial do time de qualquer participante. */
export function parcialDoTimeQuery(timeId: number) {
  return queryOptions({
    queryKey: ['parciais', 'times', timeId],
    queryFn: ({ signal }) => apiFetch<ParcialDoTime>(`/api/parciais/times/${timeId}`, { signal }),
    refetchInterval: intervalo,
  });
}
