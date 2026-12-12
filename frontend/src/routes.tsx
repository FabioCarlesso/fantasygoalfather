import type { RouteObject } from 'react-router';
import { RequireAdmin } from './auth/RequireAdmin';
import { RequireAuth } from './auth/RequireAuth';
import { AppShell } from './components/AppShell';
import { PublicLayout } from './components/PublicLayout';
import { UserMenu } from './components/UserMenu';
import { AtletasAdminPage } from './pages/admin/AtletasAdminPage';
import { AuditoriaAdminPage } from './pages/admin/AuditoriaAdminPage';
import { PartidaAdminPage } from './pages/admin/PartidaAdminPage';
import { PatrimonioAdminPage } from './pages/admin/PatrimonioAdminPage';
import { RodadaAdminPage } from './pages/admin/RodadaAdminPage';
import { SaudeAdminPage } from './pages/admin/SaudeAdminPage';
import { AdminPage } from './pages/AdminPage';
import { ApresentacaoPage } from './pages/ApresentacaoPage';
import { AtivarPage } from './pages/AtivarPage';
import { ContaPage } from './pages/ContaPage';
import { ConviteLigaPage } from './pages/ConviteLigaPage';
import { EscalacaoPage } from './pages/EscalacaoPage';
import { GestaoLigaPage } from './pages/GestaoLigaPage';
import { HomePage } from './pages/HomePage';
import { LigaPage } from './pages/LigaPage';
import { LoginPage } from './pages/LoginPage';
import { MercadoPage } from './pages/MercadoPage';
import { NotFoundPage } from './pages/NotFoundPage';
import { ParciaisPage } from './pages/ParciaisPage';
import { PrivacidadePage } from './pages/PrivacidadePage';
import { TimePage } from './pages/TimePage';
import { UsuariosAdminPage } from './pages/UsuariosAdminPage';

export const routes: RouteObject[] = [
  // Apresentação pública, com layout próprio. Em `/` ela aparece para quem não está logado.
  { path: 'sobre', element: <ApresentacaoPage /> },
  {
    // Página cheia, fora do shell e sem exigir login.
    element: <PublicLayout />,
    children: [
      { path: 'login', element: <LoginPage /> },
      // Link de ativação mandado pelo ADMIN: cria a senha e entra.
      { path: 'ativar', element: <AtivarPage /> },
      // Política de privacidade: pública (exigida pelo Google para o login com Google).
      { path: 'privacidade', element: <PrivacidadePage /> },
    ],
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
          { path: 'liga/times/:id', element: <TimePage /> },
          { path: 'liga/convite/:token', element: <ConviteLigaPage /> },
          { path: 'conta', element: <ContaPage /> },
          {
            element: <RequireAdmin />,
            children: [
              { path: 'admin', element: <AdminPage /> },
              { path: 'admin/usuarios', element: <UsuariosAdminPage /> },
              { path: 'admin/rodada', element: <RodadaAdminPage /> },
              { path: 'admin/partidas/:id', element: <PartidaAdminPage /> },
              { path: 'admin/atletas', element: <AtletasAdminPage /> },
              { path: 'admin/patrimonio', element: <PatrimonioAdminPage /> },
              { path: 'admin/saude', element: <SaudeAdminPage /> },
              { path: 'admin/auditoria', element: <AuditoriaAdminPage /> },
              { path: 'liga/gestao', element: <GestaoLigaPage /> },
            ],
          },
          { path: '*', element: <NotFoundPage /> },
        ],
      },
    ],
  },
];
