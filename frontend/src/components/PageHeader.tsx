import type { ReactNode } from 'react';

interface PageHeaderProps {
  title: string;
  children?: ReactNode;
}

export function PageHeader({ title, children }: PageHeaderProps) {
  return (
    <header className="mb-5">
      <h1 className="font-display text-3xl tracking-wide text-text">{title}</h1>
      {children && <p className="mt-2 text-text-muted">{children}</p>}
    </header>
  );
}
