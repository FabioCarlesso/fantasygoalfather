import { NavLink } from 'react-router';
import { NAV_ITEMS } from '../layout/navItems';

/** Navegação inferior do celular (< 900 px). */
export function BottomNav() {
  return (
    <nav
      aria-label="Navegação principal"
      className="fixed inset-x-0 bottom-0 z-10 border-t border-border bg-surface pb-[env(safe-area-inset-bottom)]"
    >
      <ul className="grid grid-cols-5 pr-[env(safe-area-inset-right)] pl-[env(safe-area-inset-left)]">
        {NAV_ITEMS.map(({ to, label, Icon }) => (
          <li key={to} className="min-w-0">
            <NavLink
              to={to}
              end={to === '/'}
              className="relative flex min-h-14 flex-col items-center justify-center gap-1 px-1 py-2 text-xs font-medium text-text-muted transition-colors hover:text-text aria-[current=page]:font-bold aria-[current=page]:text-primary"
            >
              {({ isActive }) => (
                <>
                  {/* Indicador de item ativo: não depende só da cor. */}
                  {isActive && (
                    <span
                      aria-hidden="true"
                      className="absolute inset-x-3 top-0 h-1 rounded-b-full bg-primary"
                    />
                  )}
                  <Icon size={22} aria-hidden="true" strokeWidth={isActive ? 2.5 : 2} />
                  <span className="max-w-full truncate">{label}</span>
                </>
              )}
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  );
}
