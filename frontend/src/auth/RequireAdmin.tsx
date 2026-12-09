import { Link, Navigate, Outlet } from 'react-router';
import { PageHeader } from '../components/PageHeader';
import { EstadoSessao } from './RequireAuth';
import { useMe } from './useMe';

/** Só deixa passar ADMIN. Usar dentro de RequireAuth. */
export function RequireAdmin() {
  const { data: usuario, isPending, isError, refetch } = useMe();

  if (isPending) return <EstadoSessao />;
  if (isError) return <EstadoSessao erro onRetry={() => void refetch()} />;
  if (!usuario) return <Navigate to="/login" replace />;
  if (usuario.papel !== 'ADMIN') {
    return (
      <>
        <PageHeader title="Acesso restrito">Esta área é só do administrador da liga.</PageHeader>
        <Link
          to="/"
          className="inline-flex min-h-touch items-center rounded-md bg-primary px-5 font-semibold text-on-primary"
        >
          Voltar ao início
        </Link>
      </>
    );
  }
  return <Outlet />;
}
