import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { Logo } from './Logo';
import { PatrimonioResumo } from './PatrimonioResumo';
import { ThemeToggle } from './ThemeToggle';

interface TopBarProps {
  /** Menu do usuário logado (#9), no canto direito. */
  userMenu?: ReactNode;
}

/** Cabeçalho do celular (< 900 px): logo, patrimônio, tema e menu do usuário. */
export function TopBar({ userMenu }: TopBarProps) {
  return (
    <header
      aria-label="Cabeçalho do app"
      className="sticky top-0 z-10 border-b border-border bg-surface/95 pt-[env(safe-area-inset-top)] backdrop-blur"
    >
      <div className="flex items-center gap-3 py-2 pr-[max(var(--space-4),env(safe-area-inset-right))] pl-[max(var(--space-4),env(safe-area-inset-left))]">
        <Link
          to="/"
          className="flex min-h-touch min-w-0 flex-1 items-center gap-2"
          aria-label="Goalfather, início"
        >
          <Logo className="size-9 shrink-0" />
          <span className="flex min-w-0 flex-col leading-none">
            <span className="truncate font-display text-2xl tracking-wide text-primary">
              Goalfather
            </span>
            <span className="truncate text-xs text-text-muted">O fantasy da Garela</span>
          </span>
        </Link>
        <PatrimonioResumo variant="compact" />
        <ThemeToggle compact />
        {userMenu}
      </div>
    </header>
  );
}
