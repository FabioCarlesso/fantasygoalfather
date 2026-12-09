import type { RouteObject } from 'react-router';
import { AppShell } from './components/AppShell';
import { PublicLayout } from './components/PublicLayout';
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
    // Página cheia, fora do shell.
    element: <PublicLayout />,
    children: [{ path: 'login', element: <LoginPage /> }],
  },
  {
    // Telas do jogo. O menu do usuário (#9) entra via <AppShell userMenu={...} />.
    element: <AppShell />,
    children: [
      { index: true, element: <HomePage /> },
      { path: 'mercado', element: <MercadoPage /> },
      { path: 'escalacao', element: <EscalacaoPage /> },
      { path: 'parciais', element: <ParciaisPage /> },
      { path: 'liga', element: <LigaPage /> },
      { path: 'admin', element: <AdminPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
