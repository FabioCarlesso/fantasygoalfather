import { House, Shirt, Store, Trophy, type LucideIcon } from 'lucide-react';
import { NavLink } from 'react-router';

const ITEMS: { to: string; label: string; Icon: LucideIcon }[] = [
  { to: '/', label: 'Início', Icon: House },
  { to: '/mercado', label: 'Mercado', Icon: Store },
  { to: '/escalacao', label: 'Escalação', Icon: Shirt },
  { to: '/liga', label: 'Liga', Icon: Trophy },
];

export function BottomNav() {
  return (
    <nav
      aria-label="Navegação principal"
      className="fixed inset-x-0 bottom-0 z-10 border-t border-border bg-surface pb-[env(safe-area-inset-bottom)]"
    >
      <ul className="mx-auto grid max-w-3xl grid-cols-4 pr-[env(safe-area-inset-right)] pl-[env(safe-area-inset-left)]">
        {ITEMS.map(({ to, label, Icon }) => (
          <li key={to}>
            <NavLink
              to={to}
              end={to === '/'}
              className="flex min-h-14 flex-col items-center justify-center gap-1 px-1 py-2 text-xs font-medium text-text-muted transition-colors hover:text-text aria-[current=page]:text-primary"
            >
              <Icon size={22} aria-hidden="true" />
              <span>{label}</span>
            </NavLink>
          </li>
        ))}
      </ul>
    </nav>
  );
}
