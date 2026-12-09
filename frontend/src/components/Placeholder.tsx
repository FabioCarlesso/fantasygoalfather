import type { ReactNode } from 'react';

/** Cartão "em construção" usado pelas páginas que ainda serão implementadas. */
export function Placeholder({ children }: { children: ReactNode }) {
  return (
    <div className="rounded-lg border border-dashed border-border bg-surface p-5 text-sm text-text-muted shadow-sm">
      {children}
    </div>
  );
}
