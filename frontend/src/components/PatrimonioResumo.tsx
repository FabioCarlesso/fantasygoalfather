import { formatarCartoletas } from '../lib/formato';
import { usePatrimonio } from '../mocks/patrimonio';

interface PatrimonioResumoProps {
  /** `compact`: só o patrimônio (cabeçalho do celular). `card`: patrimônio e saldo (barra lateral). */
  variant: 'compact' | 'card';
}

export function PatrimonioResumo({ variant }: PatrimonioResumoProps) {
  const { patrimonio, saldo } = usePatrimonio();

  if (variant === 'compact') {
    return (
      <p className="flex shrink-0 flex-col items-end leading-tight tabular-nums">
        <span className="text-xs text-text-muted">Patrimônio</span>
        <strong className="text-sm text-text">{formatarCartoletas(patrimonio)}</strong>
      </p>
    );
  }

  return (
    <dl className="flex flex-col gap-1 rounded-md border border-border bg-surface-2 p-3 tabular-nums">
      <div className="flex flex-col">
        <dt className="text-xs text-text-muted">Patrimônio</dt>
        <dd className="text-lg font-bold text-text">{formatarCartoletas(patrimonio)}</dd>
      </div>
      <div className="flex items-baseline justify-between gap-2 text-sm">
        <dt className="text-text-muted">Saldo</dt>
        <dd className={saldo < 0 ? 'font-semibold text-danger' : 'font-semibold text-success'}>
          {formatarCartoletas(saldo)}
        </dd>
      </div>
    </dl>
  );
}
