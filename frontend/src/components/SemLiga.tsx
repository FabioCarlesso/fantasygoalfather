import { Link } from 'react-router';
import { useMe } from '../auth/useMe';
import { Card } from './Card';

/** Aviso para quem ainda não está em nenhuma liga. */
export function SemLiga() {
  const { data: eu } = useMe();
  return (
    <Card title="Você ainda não está em uma liga">
      <p className="text-sm text-text-muted">
        Peça o link de convite ao administrador do grupo e abra-o aqui no celular ou no computador.
      </p>
      {eu?.papel === 'ADMIN' && (
        <Link
          to="/liga/gestao"
          className="mt-3 inline-flex min-h-touch items-center font-semibold text-primary"
        >
          Criar ou gerenciar a liga
        </Link>
      )}
    </Card>
  );
}
