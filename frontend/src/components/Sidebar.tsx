import type { ReactNode } from 'react';
import { Link, NavLink } from 'react-router';
import { NAV_ITEMS } from '../layout/navItems';
import { Logo } from './Logo';
import { PatrimonioResumo } from './PatrimonioResumo';
import { ThemeToggle } from './ThemeToggle';

interface SidebarProps {
  /** Menu do usuário logado (#9), mostrado acima do resumo de patrimônio. */
  userMenu?: ReactNode;
}

/** Barra lateral fixa da web (≥ 900 px). */
export function Sidebar({ userMenu }: SidebarProps) {
  return (
    <aside className="sticky top-0 flex h-dvh w-60 shrink-0 flex-col gap-5 overflow-y-auto border-r border-border bg-surface px-3 py-5">
      <Link
        to="/"
        className="flex min-h-touch items-center gap-2 px-2"
        aria-label="Goalfather, início"
      >
        <Logo className="size-10" />
        <span className="flex flex-col leading-none">
          <span className="font-display text-2xl tracking-wide text-primary">Goalfather</span>
          <span className="text-xs text-text-muted">O fantasy da Garela</span>
        </span>
      </Link>

      <nav aria-label="Navegação principal">
        <ul className="flex flex-col gap-1">
          {NAV_ITEMS.map(({ to, label, Icon }) => (
            <li key={to}>
              <NavLink
                to={to}
                end={to === '/'}
                className="flex min-h-touch items-center gap-3 rounded-md border-l-4 border-transparent px-3 text-md font-medium text-text-muted transition-colors hover:bg-surface-2 hover:text-text aria-[current=page]:border-primary aria-[current=page]:bg-surface-2 aria-[current=page]:font-bold aria-[current=page]:text-primary"
              >
                {({ isActive }) => (
                  <>
                    <Icon size={20} aria-hidden="true" strokeWidth={isActive ? 2.5 : 2} />
                    <span>{label}</span>
                  </>
                )}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>

      <div className="mt-auto flex flex-col gap-3">
        {userMenu}
        <PatrimonioResumo variant="card" />
        <ThemeToggle />
      </div>
    </aside>
  );
}
