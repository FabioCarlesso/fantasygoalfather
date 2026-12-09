import { Outlet, ScrollRestoration } from 'react-router';
import { BottomNav } from './BottomNav';
import { TopBar } from './TopBar';

export function Layout() {
  return (
    <div className="flex min-h-dvh flex-col">
      <TopBar />
      <main className="mx-auto w-full max-w-3xl flex-1 px-4 pt-5 pb-[calc(var(--space-8)+3.5rem+env(safe-area-inset-bottom))]">
        <Outlet />
      </main>
      <BottomNav />
      <ScrollRestoration />
    </div>
  );
}
