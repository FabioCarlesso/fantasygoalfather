import { useQuery } from '@tanstack/react-query';
import { regrasQuery } from '../api/regras';
import { useIsWeb } from '../layout/useMediaQuery';
import { formatarVariacao } from '../lib/formato';
import { Card } from './Card';

/** Pesos dos scouts (`GET /api/regras`): recolhida no celular, aberta na web. */
export function LegendaScouts() {
  const isWeb = useIsWeb();
  const { data: regras } = useQuery(regrasQuery);
  if (!regras || regras.scouts.length === 0) return null;

  const lista = (
    <dl className="grid grid-cols-[auto_1fr_auto] gap-x-3 gap-y-1 text-sm">
      {[...regras.scouts]
        .sort((a, b) => b.peso - a.peso)
        .map((s) => (
          <div key={s.codigo} className="contents">
            <dt className="font-bold">{s.codigo}</dt>
            <dd className="min-w-0 break-words text-text-muted">{s.descricao}</dd>
            <dd
              className={`text-right font-semibold tabular-nums ${s.peso < 0 ? 'text-danger' : 'text-success'}`}
            >
              {formatarVariacao(s.peso)}
            </dd>
          </div>
        ))}
    </dl>
  );

  if (isWeb) return <Card title="Legenda dos scouts">{lista}</Card>;
  return (
    <details className="rounded-lg border border-border bg-surface px-4">
      <summary className="flex min-h-touch cursor-pointer items-center font-bold">
        Legenda dos scouts
      </summary>
      <div className="pb-4">{lista}</div>
    </details>
  );
}
