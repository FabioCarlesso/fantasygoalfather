import { keepPreviousData, queryOptions } from '@tanstack/react-query';
import { apiFetch } from './client';
import type { Clube, StatusAtleta, StatusRodada } from './mercado';
import type { Posicao } from './regras';

/** Prefixo das consultas do painel: invalidar `['admin']` atualiza todas. */
export const ADMIN_KEY = ['admin'] as const;

export interface Pagina<T> {
  content: T[];
  page: { size: number; number: number; totalElements: number; totalPages: number };
}

/** Monta `?a=1&b=2` sem os vazios. */
function parametros(valores: Record<string, string | number | undefined>): string {
  const busca = new URLSearchParams();
  for (const [chave, valor] of Object.entries(valores)) {
    if (valor !== undefined && valor !== '') busca.set(chave, String(valor));
  }
  const texto = busca.toString();
  return texto ? `?${texto}` : '';
}

// Rodada ------------------------------------------------------------------------------------------

export type StatusPartida = 'AGENDADA' | 'EM_ANDAMENTO' | 'ENCERRADA' | 'ADIADA' | 'CANCELADA';
export type SituacaoPartida = 'PRONTA' | 'FORA_DA_JANELA' | 'NAO_ENCERRADA' | 'AGUARDANDO_SCOUTS';

export interface PartidaCiclo {
  id: number;
  dataHora: string | null;
  status: StatusPartida;
  casa: string;
  visitante: string;
  placarCasa: number | null;
  placarVisitante: number | null;
  situacao: SituacaoPartida;
  atletasComScouts: number;
  buscaDefinitiva: boolean;
  resultadoManual: boolean;
  scoutsManuais: boolean;
}

/** Ciclo da rodada como o ADMIN vê (`GET /api/admin/rodadas/ciclo`). */
export interface CicloAdmin {
  temporada: number;
  rodada: number;
  status: StatusRodada;
  atual: boolean;
  mercadoAberto: boolean;
  fechamentoMercado: string | null;
  fechamentoCalculado: boolean;
  marcos: { ultimaApuracaoEm: string | null; consolidadaEm: string | null };
  partidas: { total: number; encerradas: number; prontas: number; foraDaJanela: number };
  pontuacoes: number;
  transicoesPermitidas: StatusRodada[];
  detalhes: PartidaCiclo[];
  pendencias: string[];
  podeReprocessar: boolean;
}

/** O que uma ação do ciclo fez. */
export interface ResumoCiclo {
  situacao: 'EXECUTADO' | 'IGNORADO' | 'SEM_RODADA';
  rodada: number | null;
  status: StatusRodada | null;
  acoes: string[];
  pendencias: string[];
}

const RODADAS = '/api/admin/rodadas';

export const cicloAdminQuery = (rodada?: string) =>
  queryOptions({
    queryKey: [...ADMIN_KEY, 'ciclo', rodada ?? 'atual'],
    queryFn: ({ signal }) =>
      apiFetch<CicloAdmin>(`${RODADAS}${rodada ? `/${encodeURIComponent(rodada)}` : ''}/ciclo`, {
        signal,
      }),
    refetchInterval: 60_000,
  });

export function mudarStatusRodada(
  rodada: number,
  status: StatusRodada,
  fechamentoMercado?: string,
): Promise<ResumoCiclo> {
  return apiFetch(`${RODADAS}/${rodada}/status`, {
    method: 'POST',
    json: { status, fechamentoMercado },
  });
}

export function apurarRodada(rodada: number): Promise<ResumoCiclo> {
  return apiFetch(`${RODADAS}/${rodada}/apuracao`, { method: 'POST' });
}

export function reprocessarRodada(rodada: number): Promise<ResumoCiclo> {
  return apiFetch(`${RODADAS}/${rodada}/reprocessamento`, { method: 'POST' });
}

export function avancarCiclo(): Promise<ResumoCiclo> {
  return apiFetch(`${RODADAS}/ciclo/avancar`, { method: 'POST' });
}

// Partida -----------------------------------------------------------------------------------------

export interface ClubePartida {
  id: number;
  nome: string;
  abreviacao: string;
}

/** Linha da grade de scouts. `entrouEmCampo` nulo: sem participação gravada. */
export interface AtletaPartida {
  id: number;
  apelido: string;
  posicao: Posicao;
  clubeId: number | null;
  entrouEmCampo: boolean | null;
  minutos: number | null;
  scouts: Record<string, number>;
  /** Códigos corrigidos pelo ADMIN: a API não os altera. */
  manuais: string[];
  participacaoManual: boolean;
}

export interface PartidaAdmin {
  id: number;
  rodada: number;
  statusRodada: StatusRodada;
  dataHora: string | null;
  status: StatusPartida;
  casa: ClubePartida;
  visitante: ClubePartida;
  placarCasa: number | null;
  placarVisitante: number | null;
  situacao: SituacaoPartida;
  /** Tem ID na API-Football. */
  naApi: boolean;
  resultadoManual: boolean;
  scoutsManuais: boolean;
  atletas: AtletaPartida[];
}

export interface DadosResultado {
  status: StatusPartida;
  placarCasa: number | null;
  placarVisitante: number | null;
  dataHora?: string;
}

/** O que vier vira manual; o que faltar fica como está. */
export interface LinhaScouts {
  atletaId: number;
  entrouEmCampo?: boolean;
  minutos?: number;
  scouts: Record<string, number>;
}

const partidaUrl = (id: number) => `/api/admin/partidas/${id}`;

export const partidaAdminQuery = (id: number) =>
  queryOptions({
    queryKey: [...ADMIN_KEY, 'partida', id],
    queryFn: ({ signal }) => apiFetch<PartidaAdmin>(partidaUrl(id), { signal }),
  });

export function salvarResultado(id: number, dados: DadosResultado): Promise<PartidaAdmin> {
  return apiFetch(`${partidaUrl(id)}/resultado`, { method: 'PUT', json: dados });
}

export function devolverResultado(id: number): Promise<PartidaAdmin> {
  return apiFetch(`${partidaUrl(id)}/resultado`, { method: 'DELETE' });
}

export function salvarScouts(id: number, atletas: LinhaScouts[]): Promise<PartidaAdmin> {
  return apiFetch(`${partidaUrl(id)}/scouts`, { method: 'PUT', json: { atletas } });
}

/** `true`: pronta só com os scouts manuais; `false`: volta a usar a API. */
export function marcarPronta(id: number, pronta: boolean): Promise<PartidaAdmin> {
  return apiFetch(`${partidaUrl(id)}/pronta`, { method: pronta ? 'PUT' : 'DELETE' });
}

export function reprocessarPartida(id: number): Promise<ResumoCiclo> {
  return apiFetch(`${partidaUrl(id)}/reprocessamento`, { method: 'POST' });
}

// Status dos atletas ------------------------------------------------------------------------------

export type OrigemStatus = 'AUTOMATICO' | 'MANUAL';

export interface AtletaStatus {
  id: number;
  nome: string;
  apelido: string;
  posicao: Posicao;
  clube: Clube | null;
  status: StatusAtleta;
  statusOrigem: OrigemStatus;
}

/** Filtros como estão na URL da tela (texto; vazio = todos). */
export interface FiltrosAtletas {
  clube: string;
  posicao: string;
  status: string;
  origem: string;
  busca: string;
  pagina: number;
}

export const atletasStatusQuery = ({ pagina, ...filtros }: FiltrosAtletas) =>
  queryOptions({
    queryKey: [...ADMIN_KEY, 'atletas', filtros, pagina],
    queryFn: ({ signal }) =>
      apiFetch<Pagina<AtletaStatus>>(
        `/api/admin/mercado/atletas${parametros({ ...filtros, page: pagina })}`,
        { signal },
      ),
    placeholderData: keepPreviousData,
  });

export const clubesQuery = queryOptions({
  queryKey: ['clubes'],
  queryFn: ({ signal }) => apiFetch<Pagina<Clube>>('/api/clubes?size=200&sort=nome', { signal }),
  staleTime: 5 * 60_000,
});

export function definirStatusAtleta(id: number, status: StatusAtleta): Promise<unknown> {
  return apiFetch(`/api/admin/mercado/atletas/${id}/status`, { method: 'PUT', json: { status } });
}

export function devolverStatusAtleta(id: number): Promise<unknown> {
  return apiFetch(`/api/admin/mercado/atletas/${id}/status`, { method: 'DELETE' });
}

export interface ResumoContundidos {
  situacao: 'CONCLUIDA' | 'ADIADA';
  contundidos: number;
  recuperados: number;
  mensagem: string | null;
}

export function atualizarContundidos(): Promise<ResumoContundidos> {
  return apiFetch('/api/admin/mercado/contundidos', { method: 'POST' });
}

// Saúde -------------------------------------------------------------------------------------------

export interface ExecucaoJob {
  id: number;
  job: string;
  rodada: number | null;
  status: 'EXECUTANDO' | 'SUCESSO' | 'FALHA';
  inicio: string;
  duracaoMs: number | null;
  erro: string | null;
}

export interface PainelSaude {
  jobs: {
    job: string;
    intervaloMaximo: string | null;
    ultimaExecucao: ExecucaoJob | null;
    atrasado: boolean;
  }[];
  ultimasExecucoes: ExecucaoJob[];
  falhasRecentes: ExecucaoJob[];
  alertasRecentes: { chave: string; enviadoEm: string }[];
  cota: {
    consumoHoje: number;
    limiteDiario: number;
    percentual: number;
    percentualAlerta: number;
  } | null;
  alertas: { discord: boolean; telegram: boolean };
}

export const saudeQuery = queryOptions({
  queryKey: [...ADMIN_KEY, 'saude'],
  queryFn: ({ signal }) => apiFetch<PainelSaude>('/api/admin/observabilidade', { signal }),
  refetchInterval: 60_000,
});

// Auditoria ---------------------------------------------------------------------------------------

export type ResultadoAuditoria = 'SUCESSO' | 'FALHA' | 'NEGADO';

export interface RegistroAuditoria {
  id: number;
  quando: string;
  usuario: string;
  /** Método e rota, ex.: `PUT /api/admin/mercado/atletas/{id}/status`. */
  acao: string;
  caminho: string;
  resultado: ResultadoAuditoria;
  statusHttp: number;
  detalhe: string | null;
}

export const auditoriaQuery = (pagina: number, resultado: string) =>
  queryOptions({
    queryKey: [...ADMIN_KEY, 'auditoria', resultado, pagina],
    queryFn: ({ signal }) =>
      apiFetch<Pagina<RegistroAuditoria>>(
        `/api/admin/auditoria${parametros({ resultado, page: pagina })}`,
        { signal },
      ),
    placeholderData: keepPreviousData,
    // O log muda a cada ação: sempre busca de novo ao abrir a tela.
    staleTime: 0,
  });

// Patrimônio (#64) --------------------------------------------------------------------------------

export type SituacaoCredito = 'VALE' | 'ESTORNADO' | 'CONSOLIDADO';

export interface CreditoPatrimonio {
  id: number;
  valor: number;
  motivo: string;
  /** Primeira rodada em que o crédito vale. */
  rodada: number;
  criadoPor: string | null;
  criadoEm: string;
  estornadoEm: string | null;
  situacao: SituacaoCredito;
  /** Ainda dá para estornar: valendo e com a rodada antes da apuração. */
  estornavel: boolean;
}

/** Créditos da temporada (`GET /api/admin/patrimonio/creditos`). */
export interface CreditosPatrimonio {
  temporada: number;
  /** Rodada em que um crédito dado agora vale; nulo com a temporada encerrada. */
  rodadaDoNovo: number | null;
  /** Quantos times recebem um crédito novo. */
  times: number;
  creditos: CreditoPatrimonio[];
}

const CREDITOS = '/api/admin/patrimonio/creditos';

export const creditosQuery = queryOptions({
  queryKey: [...ADMIN_KEY, 'creditos'],
  queryFn: ({ signal }) => apiFetch<CreditosPatrimonio>(CREDITOS, { signal }),
});

export function criarCredito(valor: number, motivo: string): Promise<CreditoPatrimonio> {
  return apiFetch<CreditoPatrimonio>(CREDITOS, { method: 'POST', json: { valor, motivo } });
}

export function estornarCredito(id: number): Promise<CreditoPatrimonio> {
  return apiFetch<CreditoPatrimonio>(`${CREDITOS}/${id}/estorno`, { method: 'POST' });
}
