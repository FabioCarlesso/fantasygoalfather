import { useQuery } from '@tanstack/react-query';
import { getHealth } from '../api/client';

type State = 'checking' | 'online' | 'offline';

const LABEL: Record<State, string> = {
  checking: 'Verificando servidor…',
  online: 'Servidor online',
  offline: 'Servidor offline',
};

const DOT: Record<State, string> = {
  checking: 'bg-warning',
  online: 'bg-success',
  offline: 'bg-danger',
};

/** Indicador discreto do status do backend (/actuator/health). Nunca lança erro para a UI. */
export function HealthBadge() {
  const { data, isPending, isError } = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => getHealth(signal),
    retry: false,
    refetchInterval: 60_000,
  });

  const state: State = isPending
    ? 'checking'
    : !isError && data?.status === 'UP'
      ? 'online'
      : 'offline';

  return (
    <span
      role="status"
      data-state={state}
      className="inline-flex items-center gap-2 rounded-full border border-border bg-surface-2 px-3 py-1 text-xs text-text-muted"
    >
      <span aria-hidden="true" className={`size-2 rounded-full ${DOT[state]}`} />
      {LABEL[state]}
    </span>
  );
}
