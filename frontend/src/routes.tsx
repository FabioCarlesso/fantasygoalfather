import type { RouteObject } from 'react-router';
import { RequireAdmin } from './auth/RequireAdmin';
import { RequireAuth } from './auth/RequireAuth';
import { Layout } from './components/Layout';
import { AdminPage } from './pages/AdminPage';
import { EscalacaoPage } from './pages/EscalacaoPage';
import { HomePage } from './pages/HomePage';
import { LigaPage } from './pages/LigaPage';
import { LoginPage } from './pages/LoginPage';
import { MercadoPage } from './pages/MercadoPage';
import { NotFoundPage } from './pages/NotFoundPage';

export const routes: RouteObject[] = [
  {
    element: <Layout />,
    children: [
      {
        // Tudo aqui exige login; /admin exige também o papel ADMIN.
        element: <RequireAuth />,
        children: [
          { index: true, element: <HomePage /> },
          { path: 'mercado', element: <MercadoPage /> },
          { path: 'escalacao', element: <EscalacaoPage /> },
          { path: 'liga', element: <LigaPage /> },
          { element: <RequireAdmin />, children: [{ path: 'admin', element: <AdminPage /> }] },
        ],
      },
      { path: 'login', element: <LoginPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
