import type { SituacaoPartida, StatusPartida } from '../../api/admin';
import type { StatusRodada } from '../../api/mercado';

export const STATUS_RODADA: Record<StatusRodada, string> = {
  ABERTO: 'Mercado aberto',
  FECHADO: 'Mercado fechado',
  EM_APURACAO: 'Em apuração',
  CONSOLIDADA: 'Consolidada',
};

export const STATUS_PARTIDA: Record<StatusPartida, string> = {
  AGENDADA: 'Agendada',
  EM_ANDAMENTO: 'Em andamento',
  ENCERRADA: 'Encerrada',
  ADIADA: 'Adiada',
  CANCELADA: 'Cancelada',
};

export const SITUACAO_PARTIDA: Record<SituacaoPartida, { texto: string; classe: string }> = {
  PRONTA: { texto: 'Pronta', classe: 'border-success text-success' },
  FORA_DA_JANELA: { texto: 'Fora da rodada', classe: 'border-border text-text-muted' },
  NAO_ENCERRADA: { texto: 'Não encerrada', classe: 'border-warning text-warning' },
  AGUARDANDO_SCOUTS: { texto: 'Faltam scouts', classe: 'border-warning text-warning' },
};

/** Data e hora curtas (`27/01/2027, 21:30`); sem valor, `–`. */
export function dataHora(iso: string | null | undefined): string {
  return iso
    ? new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
    : '–';
}

/** Data ISO no formato do `<input type="datetime-local">` (horário do aparelho). */
export function paraCampoData(iso: string | null): string {
  if (!iso) return '';
  const data = new Date(iso);
  return new Date(data.getTime() - data.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
}

/** Valor do `<input type="datetime-local">` em ISO (UTC); vazio: indefinido. */
export function deCampoData(valor: string): string | undefined {
  return valor ? new Date(valor).toISOString() : undefined;
}
