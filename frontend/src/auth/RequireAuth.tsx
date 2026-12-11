import { useEffect } from 'react';
import { Navigate, Outlet, useLocation } from 'react-router';
import { ApresentacaoPage } from '../pages/ApresentacaoPage';
import { guardarConvitePendente, lerConvitePendente } from './convitePendente';
import { useMe } from './useMe';

/** Carregando ou falha ao consultar a sessão: mensagens comuns aos guardas. */
export function EstadoSessao({ erro, onRetry }: { erro?: boolean; onRetry?: () => void }) {
  if (!erro) {
    return (
      <p role="status" className="py-8 text-center text-sm text-text-muted">
        Carregando…
      </p>
    );
  }
  return (
    <div
      role="alert"
      className="rounded-lg border border-border bg-surface p-5 text-sm text-text shadow-sm"
    >
      <p className="font-semibold">Não foi possível falar com o servidor.</p>
      <p className="mt-1 text-text-muted">Confira sua conexão e tente de novo.</p>
      <button
        type="button"
        onClick={onRetry}
        className="mt-4 inline-flex min-h-touch items-center rounded-md bg-primary px-5 font-semibold text-on-primary"
      >
        Tentar de novo
      </button>
    </div>
  );
}

/** Só deixa passar quem está logado; os demais vão para /login (em `/`, para a apresentação). */
export function RequireAuth() {
  const { data: usuario, isPending, isError, refetch } = useMe();
  const location = useLocation();
  const semSessao = usuario === null;

  useEffect(() => {
    if (semSessao) guardarConvitePendente(location.pathname);
  }, [semSessao, location.pathname]);

  if (isPending) return <EstadoSessao />;
  if (isError) return <EstadoSessao erro onRetry={() => void refetch()} />;
  // Visitante sem login no endereço raiz vê a apresentação do app, não o formulário de login.
  if (!usuario && location.pathname === '/') return <ApresentacaoPage />;
  if (!usuario) return <Navigate to="/login" replace state={{ de: location.pathname }} />;
  // Entrou por um caminho que volta para o início (Google, ativação): retoma o convite da liga.
  const convite = location.pathname === '/' ? lerConvitePendente() : null;
  if (convite) return <Navigate to={convite} replace />;
  return <Outlet />;
}
