import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Implementação: issue #22 (painel administrativo).
export function AdminPage() {
  return (
    <>
      <PageHeader title="Administração">Área restrita ao administrador da liga.</PageHeader>
      <Placeholder>
        Em breve: controle das rodadas, abertura e fechamento do mercado, ajustes de pontuação e
        gestão dos participantes.
      </Placeholder>
    </>
  );
}
