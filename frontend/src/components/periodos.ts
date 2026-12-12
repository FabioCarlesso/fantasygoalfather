import type { Periodo, TipoPeriodo } from '../api/ligas';

/** Período mostrado ao abrir a aba: o em andamento, senão o último encerrado, senão o primeiro. */
export function periodoPadrao(periodos: Periodo[]): Periodo | undefined {
  return (
    periodos.find((p) => p.status === 'EM_ANDAMENTO') ??
    periodos.filter((p) => p.status === 'ENCERRADO').at(-1) ??
    periodos[0]
  );
}

/** "Rodadas 1 a 19" ou "Rodada 5". */
export function textoRodadas(periodo: Periodo): string {
  const primeira = periodo.rodadas[0];
  const ultima = periodo.rodadas.at(-1);
  return primeira === ultima ? `Rodada ${primeira}` : `Rodadas ${primeira} a ${ultima}`;
}

/** Situação em palavras: "2 de 19 rodadas encerradas", "Encerrado", "Ainda não começou". */
export function textoSituacao(periodo: Periodo): string {
  switch (periodo.status) {
    case 'ENCERRADO':
      return 'Encerrado';
    case 'EM_ANDAMENTO':
      return `${periodo.encerradas} de ${periodo.rodadas.length} rodadas encerradas`;
    default:
      return 'Ainda não começou';
  }
}

export const NOME_TIPO: Record<TipoPeriodo, { singular: string; plural: string }> = {
  TURNO: { singular: 'Turno', plural: 'turnos' },
  MES: { singular: 'Mês', plural: 'meses' },
};
