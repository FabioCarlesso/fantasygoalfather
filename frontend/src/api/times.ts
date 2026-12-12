import { queryOptions } from '@tanstack/react-query';
import { ApiError, apiFetch } from './client';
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

/** Reserva por posição (#55): fora do custo; `substituiu` é o titular em cujo lugar entrou (após a consolidação). */
export interface ReservaEscalada {
  id: number;
  apelido: string;
  posicao: Posicao;
  clube: Clube | null;
  status: StatusAtleta;
  fotoUrl: string | null;
  preco: number | null;
  pontos: number | null;
  substituiu: number | null;
  /** Reserva de luxo (#33). */
  luxo: boolean;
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
  reservas: ReservaEscalada[];
  /** Créditos de patrimônio (#64) que passam a valer nesta rodada, já somados ao patrimônio. Ausente em backend antigo. */
  creditos?: { valor: number; motivo: string }[];
}

/** O participante ainda não criou o time? */
export function semTime(erro: unknown): boolean {
  return erro instanceof ApiError && erro.corpo?.codigo === 'TIME_INEXISTENTE';
}

/** 404 com `codigo` TIME_INEXISTENTE enquanto o participante não criou o time. */
export const meuTimeQuery = queryOptions({
  queryKey: ['times', 'meu'],
  queryFn: ({ signal }) => apiFetch<Time>('/api/times/meu', { signal }),
  // Não ter time é uma resposta esperada: não adianta tentar de novo.
  retry: (falhas, erro) => !(erro instanceof ApiError && erro.status === 404) && falhas < 1,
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

/** Cria ou edita o time do participante (409 NOME_EM_USO se outro time já usa o nome). */
export function salvarTime(dados: { nome: string; escudo: string | null }): Promise<Time> {
  return apiFetch<Time>('/api/times/meu', { method: 'PUT', json: dados });
}

/** Corpo de `PUT /api/times/meu/escalacao`. */
export interface EscalacaoPedido {
  esquema: string;
  atletas: number[];
  capitao: number | null;
  /** Até um reserva por posição de jogador. */
  reservas: number[];
  /** Reserva de luxo: um dos reservas, ou nulo. */
  reservaLuxo: number | null;
}

/** Salva a escalação da rodada atual (422 com `erros` se viola regras; 423 com o mercado fechado). */
export function salvarEscalacao(pedido: EscalacaoPedido): Promise<Escalacao> {
  return apiFetch<Escalacao>('/api/times/meu/escalacao', { method: 'PUT', json: pedido });
}
