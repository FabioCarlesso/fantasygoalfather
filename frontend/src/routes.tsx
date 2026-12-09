import type { RouteObject } from 'react-router';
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
      { index: true, element: <HomePage /> },
      { path: 'mercado', element: <MercadoPage /> },
      { path: 'escalacao', element: <EscalacaoPage /> },
      { path: 'liga', element: <LigaPage /> },
      { path: 'admin', element: <AdminPage /> },
      { path: 'login', element: <LoginPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
