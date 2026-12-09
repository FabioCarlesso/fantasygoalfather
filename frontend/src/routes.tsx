import type { RouteObject } from 'react-router';
import { RequireAdmin } from './auth/RequireAdmin';
import { RequireAuth } from './auth/RequireAuth';
import { AppShell } from './components/AppShell';
import { PublicLayout } from './components/PublicLayout';
import { UserMenu } from './components/UserMenu';
import { AdminPage } from './pages/AdminPage';
import { EscalacaoPage } from './pages/EscalacaoPage';
import { HomePage } from './pages/HomePage';
import { LigaPage } from './pages/LigaPage';
import { LoginPage } from './pages/LoginPage';
import { MercadoPage } from './pages/MercadoPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { ParciaisPage } from './pages/ParciaisPage';

export const routes: RouteObject[] = [
  {
    // Página cheia, fora do shell e sem exigir login.
    element: <PublicLayout />,
    children: [{ path: 'login', element: <LoginPage /> }],
  },
  {
    // Telas do jogo: exigem login; /admin exige também o papel ADMIN.
    element: <RequireAuth />,
    children: [
      {
        element: <AppShell userMenu={<UserMenu />} />,
        children: [
          { index: true, element: <HomePage /> },
          { path: 'mercado', element: <MercadoPage /> },
          { path: 'escalacao', element: <EscalacaoPage /> },
          { path: 'parciais', element: <ParciaisPage /> },
          { path: 'liga', element: <LigaPage /> },
          { element: <RequireAdmin />, children: [{ path: 'admin', element: <AdminPage /> }] },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
