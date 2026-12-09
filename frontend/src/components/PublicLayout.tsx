import { Outlet, ScrollRestoration } from 'react-router';
import { Logo } from './Logo';
import { ThemeToggle } from './ThemeToggle';

/** Layout de página cheia, fora do AppShell (ex.: login). */
export function PublicLayout() {
  return (
    <div className="flex min-h-dvh flex-col items-center px-4 pt-[max(var(--space-6),env(safe-area-inset-top))] pb-[max(var(--space-6),env(safe-area-inset-bottom))]">
      <div className="flex w-full max-w-md justify-end">
        <ThemeToggle />
      </div>
      <main className="flex w-full max-w-md flex-1 flex-col justify-center gap-6">
        <div className="flex items-center gap-3">
          <Logo className="size-12" />
          <span className="flex flex-col leading-none">
            <span className="font-display text-3xl tracking-wide text-primary">Goalfather</span>
            <span className="text-sm text-text-muted">O fantasy da Garela</span>
          </span>
        </div>
        <Outlet />
      </main>
      <ScrollRestoration />
    </div>
  );
}
