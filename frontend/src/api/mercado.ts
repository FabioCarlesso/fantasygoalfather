import { queryOptions, skipToken } from '@tanstack/react-query';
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

export type StatusPartida = 'AGENDADA' | 'EM_ANDAMENTO' | 'ENCERRADA' | 'ADIADA' | 'CANCELADA';

/** Jogo do Brasileirão (`GET /api/rodadas/{n}/partidas`). */
export interface Partida {
  id: number;
  rodada: number;
  casa: Clube | null;
  visitante: Clube | null;
  placarCasa: number | null;
  placarVisitante: number | null;
  /** Nulo se ainda sem data marcada. */
  dataHora: string | null;
  status: StatusPartida;
}

/** Jogos da rodada, por data e hora (uma rodada tem 10; a página cobre com folga). */
export function partidasRodadaQuery(rodada: number | undefined) {
  return queryOptions({
    queryKey: ['partidas', rodada],
    queryFn: rodada
      ? ({ signal }) =>
          apiFetch<{ content: Partida[] }>(
            `/api/rodadas/${rodada}/partidas?size=50&sort=dataHora`,
            {
              signal,
            },
          ).then((pagina) => pagina.content)
      : skipToken,
    staleTime: 5 * 60_000,
    // Com jogo em andamento, o placar se atualiza a cada minuto.
    refetchInterval: (query) =>
      query.state.data?.some((p) => p.status === 'EM_ANDAMENTO') ? 60_000 : false,
  });
}

/** Máximo de itens por página aceito pelo backend (`max-page-size` do application.yml). */
const TAMANHO_PAGINA = 200;

interface Pagina<T> {
  content: T[];
  page: { totalPages: number };
}

/** Todos os atletas do mercado da rodada, juntando as páginas. Filtros e ordenação são no cliente. */
export async function listarMercado(
  rodada: number,
  signal?: AbortSignal,
): Promise<AtletaMercado[]> {
  const buscar = (pagina: number) =>
    apiFetch<Pagina<AtletaMercado>>(
      `/api/mercado?rodada=${rodada}&size=${TAMANHO_PAGINA}&page=${pagina}`,
      { signal },
    );
  const primeira = await buscar(0);
  const restantes = await Promise.all(
    Array.from({ length: Math.max(0, primeira.page.totalPages - 1) }, (_, i) => buscar(i + 1)),
  );
  // Um atleta que mude de página entre duas buscas não pode aparecer repetido.
  const porId = new Map<number, AtletaMercado>();
  for (const pagina of [primeira, ...restantes]) {
    for (const atleta of pagina.content) porId.set(atleta.id, atleta);
  }
  return [...porId.values()];
}

/** Mercado inteiro da rodada; não busca nada enquanto ela não é conhecida. */
export function atletasMercadoQuery(rodada: number | undefined) {
  return queryOptions({
    queryKey: ['mercado', 'atletas', rodada ?? null],
    queryFn: rodada === undefined ? skipToken : ({ signal }) => listarMercado(rodada, signal),
    staleTime: 60_000,
  });
}
