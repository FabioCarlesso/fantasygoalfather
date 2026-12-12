const MINUTO = 60_000;
const HORA = 60 * MINUTO;
const DIA = 24 * HORA;

const FUSO = 'America/Sao_Paulo';
const data = new Intl.DateTimeFormat('pt-BR', { timeZone: FUSO, day: '2-digit', month: '2-digit' });
const hora = new Intl.DateTimeFormat('pt-BR', {
  timeZone: FUSO,
  hour: '2-digit',
  minute: '2-digit',
});

const diaDaSemana = new Intl.DateTimeFormat('pt-BR', { timeZone: FUSO, weekday: 'short' });

/** Hora de Brasília: `19:29`. */
export function formatarHora(iso: string): string {
  return hora.format(new Date(iso));
}

/** Dia de Brasília com o dia da semana: `Sáb 13/12`. */
export function formatarDia(iso: string): string {
  const quando = new Date(iso);
  const semana = diaDaSemana.format(quando).replace('.', '');
  return `${semana.charAt(0).toUpperCase()}${semana.slice(1)} ${data.format(quando)}`;
}

/** Data e hora de Brasília: `27/01 às 19:29`. */
export function formatarDataHora(iso: string): string {
  const quando = new Date(iso);
  return `${data.format(quando)} às ${hora.format(quando)}`;
}

/** Tempo restante: `1d 04h 12m` ou, no último dia, `04h 12m 09s`. Nunca negativo. */
export function formatarRestante(ms: number): string {
  const total = Math.max(0, ms);
  const dois = (valor: number) => String(Math.floor(valor)).padStart(2, '0');
  const horas = `${dois((total % DIA) / HORA)}h ${dois((total % HORA) / MINUTO)}m`;
  return total >= DIA
    ? `${Math.floor(total / DIA)}d ${horas}`
    : `${horas} ${dois((total % MINUTO) / 1000)}s`;
}

/** Urgência do prazo (docs/design/COMPONENTES.md): aviso com menos de 2 h, perigo com menos de 15 min. */
export function urgencia(ms: number): 'normal' | 'aviso' | 'perigo' {
  if (ms < 15 * MINUTO) return 'perigo';
  return ms < 2 * HORA ? 'aviso' : 'normal';
}
