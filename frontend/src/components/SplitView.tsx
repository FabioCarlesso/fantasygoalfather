import type { ReactNode } from 'react';
import { useIsWeb } from '../layout/useMediaQuery';

interface SplitViewProps {
  /** Coluna principal (ex.: campo da escalação). */
  primary: ReactNode;
  /** Coluna secundária (ex.: mercado). No celular fica abaixo da principal. */
  secondary: ReactNode;
  /** Rótulos acessíveis das regiões. */
  primaryLabel?: string;
  secondaryLabel?: string;
}

/** Duas colunas na web (≥ 900 px) e uma coluna no celular. */
export function SplitView({ primary, secondary, primaryLabel, secondaryLabel }: SplitViewProps) {
  const isWeb = useIsWeb();
  return (
    <div
      data-columns={isWeb ? 2 : 1}
      className={isWeb ? 'grid grid-cols-2 items-start gap-5' : 'flex flex-col gap-4'}
    >
      <section aria-label={primaryLabel} className="min-w-0">
        {primary}
      </section>
      <section aria-label={secondaryLabel} className="min-w-0">
        {secondary}
      </section>
    </div>
  );
}
