import { Link } from 'react-router';
import { Logo } from './Logo';
import { ThemeToggle } from './ThemeToggle';

export function TopBar() {
  return (
    <header className="sticky top-0 z-10 border-b border-border bg-surface/95 pt-[env(safe-area-inset-top)] backdrop-blur">
      <div className="mx-auto flex max-w-3xl items-center justify-between gap-3 px-4 py-2 pr-[max(var(--space-4),env(safe-area-inset-right))] pl-[max(var(--space-4),env(safe-area-inset-left))]">
        <Link
          to="/"
          className="flex min-h-touch items-center gap-2"
          aria-label="Goalfather, início"
        >
          <Logo className="size-9" />
          <span className="flex flex-col leading-none">
            <span className="font-display text-2xl tracking-wide text-primary">Goalfather</span>
            <span className="text-xs text-text-muted">O fantasy da Garela</span>
          </span>
        </Link>
        <ThemeToggle />
      </div>
    </header>
  );
}
