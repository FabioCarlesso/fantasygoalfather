import { queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';
import type { Clube, StatusAtleta, StatusRodada } from './mercado';
import type { Posicao } from './regras';

export interface Time {
  id: number;
  nome: string;
  escudo: string | null;
  temporada: number;
  patrimonio: number;
}

/** Regra violada (ou aviso) da escalação, em `erros` do 422 e em `avisos`. */
export interface ErroEscalacao {
  codigo: string;
  vaga: Posicao | null;
  atletaId: number | null;
  mensagem: string;
}

export interface AtletaEscalado {
  id: number;
  apelido: string;
  posicao: Posicao;
  clube: Clube | null;
  status: StatusAtleta;
  fotoUrl: string | null;
  precoCompra: number;
  pontos: number | null;
  capitao: boolean;
}

/** Escalação de um time numa rodada. Sem escalação: `esquema` nulo e `atletas` vazio. */
export interface Escalacao {
  temporada: number;
  rodada: number;
  statusRodada: StatusRodada;
  mercadoAberto: boolean;
  time: { id: number; nome: string; escudo: string | null };
  esquema: string | null;
  capitaoId: number | null;
  copiada: boolean;
  atualizadaEm: string | null;
  patrimonio: number;
  custo: number;
  saldo: number;
  pontos: number | null;
  atletas: AtletaEscalado[];
  avisos: ErroEscalacao[];
}

/** 404 com `codigo` TIME_INEXISTENTE enquanto o participante não criou o time. */
export const meuTimeQuery = queryOptions({
  queryKey: ['times', 'meu'],
  queryFn: ({ signal }) => apiFetch<Time>('/api/times/meu', { signal }),
});

export const minhaEscalacaoQuery = queryOptions({
  queryKey: ['times', 'meu', 'escalacao'],
  queryFn: ({ signal }) => apiFetch<Escalacao>('/api/times/meu/escalacao', { signal }),
});

/** Escalação de qualquer time na rodada (403 ESCALACAO_OCULTA com o mercado dela aberto). */
export function escalacaoDoTimeQuery(timeId: number, rodada: number) {
  return queryOptions({
    queryKey: ['times', timeId, 'rodadas', rodada],
    queryFn: ({ signal }) =>
      apiFetch<Escalacao>(`/api/times/${timeId}/rodadas/${rodada}`, { signal }),
  });
}
