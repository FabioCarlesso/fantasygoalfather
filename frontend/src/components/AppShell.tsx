import type { ReactNode } from 'react';
import { Outlet, ScrollRestoration } from 'react-router';
import { useIsWeb } from '../layout/useMediaQuery';
import { BottomNav } from './BottomNav';
import { Sidebar } from './Sidebar';
import { TopBar } from './TopBar';

interface AppShellProps {
  /**
   * Menu do usuário logado (#9). Aparece no cabeçalho do celular e na barra lateral da web.
   * Ex.: `<AppShell userMenu={<UserMenu />} />` em `routes.tsx`.
   */
  userMenu?: ReactNode;
}

/**
 * Layout das telas logadas.
 * - < 900 px: cabeçalho com logo e patrimônio + navegação inferior.
 * - ≥ 900 px: barra lateral fixa com navegação, patrimônio, saldo e tema; conteúdo até 1180 px.
 * A troca acompanha o `matchMedia`, sem recarregar a página.
 */
export function AppShell({ userMenu }: AppShellProps) {
  const isWeb = useIsWeb();

  return (
    <div className="flex min-h-dvh" data-layout={isWeb ? 'web' : 'mobile'}>
      {isWeb && <Sidebar userMenu={userMenu} />}
      <div className="flex min-w-0 flex-1 flex-col">
        {!isWeb && <TopBar userMenu={userMenu} />}
        <main
          className={
            isWeb
              ? 'mx-auto w-full max-w-[1180px] flex-1 px-6 pt-6 pb-8'
              : 'mx-auto w-full flex-1 px-4 pt-5 pb-[calc(var(--space-8)+3.5rem+env(safe-area-inset-bottom))]'
          }
        >
          <Outlet />
        </main>
      </div>
      {!isWeb && <BottomNav />}
      <ScrollRestoration />
    </div>
  );
}
