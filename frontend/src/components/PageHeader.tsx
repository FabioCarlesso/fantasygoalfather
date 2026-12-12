import type { ReactNode } from 'react';

interface PageHeaderProps {
  title: string;
  /** Ao lado do título; quebra para a linha de baixo se não couber (ex.: contagem do mercado). */
  extra?: ReactNode;
  children?: ReactNode;
}

export function PageHeader({ title, extra, children }: PageHeaderProps) {
  return (
    <header className="mb-5">
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
        <h1 className="font-display text-3xl tracking-wide text-text">{title}</h1>
        {extra}
      </div>
      {children && <p className="mt-2 text-text-muted">{children}</p>}
    </header>
  );
}
