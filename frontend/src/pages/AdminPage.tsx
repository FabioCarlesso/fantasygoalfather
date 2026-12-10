import { ChevronRight, Users } from 'lucide-react';
import { Link } from 'react-router';
import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Painel da rodada e de scouts: issue #22. Participantes: #42.
export function AdminPage() {
  return (
    <>
      <PageHeader title="Administração">Área restrita ao administrador da liga.</PageHeader>
      <div className="flex max-w-2xl flex-col gap-4">
        <Link
          to="/admin/usuarios"
          className="flex min-h-touch items-center gap-3 rounded-lg border border-border bg-surface p-4 shadow-sm transition-shadow hover:shadow-md"
        >
          <Users size={24} aria-hidden="true" className="shrink-0 text-primary" />
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="font-semibold text-text">Participantes</span>
            <span className="text-sm text-text-muted">
              Cadastrar, liberar o acesso e desativar contas
            </span>
          </span>
          <ChevronRight size={20} aria-hidden="true" className="text-text-muted" />
        </Link>
        <Placeholder>
          Em breve: controle das rodadas, abertura e fechamento do mercado e ajustes de pontuação.
        </Placeholder>
      </div>
    </>
  );
}
