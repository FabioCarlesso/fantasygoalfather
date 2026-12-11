import type { StatusAtleta } from '../api/mercado';

const STATUS: Record<StatusAtleta, { texto: string; cor: string }> = {
  PROVAVEL: { texto: 'Provável', cor: 'bg-status-provavel' },
  DUVIDA: { texto: 'Dúvida', cor: 'bg-status-duvida' },
  SUSPENSO: { texto: 'Suspenso', cor: 'bg-status-suspenso' },
  CONTUNDIDO: { texto: 'Contundido', cor: 'bg-status-contundido' },
  NULO: { texto: 'Nulo', cor: 'bg-status-nulo' },
};

/** Ponto colorido + texto do status do atleta. */
export function StatusBadge({ status }: { status: StatusAtleta }) {
  const { texto, cor } = STATUS[status];
  return (
    <span className="inline-flex items-center gap-1 text-xs text-text-muted">
      <span aria-hidden="true" className={`size-2 rounded-full ${cor}`} />
      {texto}
    </span>
  );
}
