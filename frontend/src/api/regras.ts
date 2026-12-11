import { queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';

export type Posicao = 'GOL' | 'LAT' | 'ZAG' | 'MEI' | 'ATA' | 'TEC';

export const POSICOES: Posicao[] = ['GOL', 'LAT', 'ZAG', 'MEI', 'ATA', 'TEC'];

export interface RegraScout {
  codigo: string;
  descricao: string;
  peso: number;
  posicoes: Posicao[];
}

export interface Esquema {
  codigo: string;
  /** Número de atletas por posição. */
  vagas: Record<Posicao, number>;
}

/** Regras da temporada (`GET /api/regras`). */
export interface Regras {
  temporada: number;
  config: {
    multiplicadorCapitao: number;
    cartoletasIniciais: number;
    minutosMinimosSg: number;
    minutosFechamentoMercado: number;
    partidaForaDaJanela: 'INVALIDA' | 'VALIDA';
    bloquearIndisponivel: boolean;
    amarelosParaSuspensao: number;
    /** Reservas por posição ligadas na temporada (#55). */
    reservas: boolean;
    /** Reserva de luxo ligada na temporada (#33); só vale com as reservas ligadas. */
    reservaLuxo: boolean;
    valorizacao: {
      k: number;
      limiar: number;
      rodadasIniciais: number;
      janelaMedia: number;
      pesoMedia: number;
      variacaoMaxima: number;
      precoMinimo: number;
    };
  };
  scouts: RegraScout[];
  esquemas: Esquema[];
}

export const regrasQuery = queryOptions({
  queryKey: ['regras'],
  queryFn: ({ signal }) => apiFetch<Regras>('/api/regras', { signal }),
  staleTime: 5 * 60_000,
});
