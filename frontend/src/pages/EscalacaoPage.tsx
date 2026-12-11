import { PageHeader } from '../components/PageHeader';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function EscalacaoPage() {
  return (
    <>
      <PageHeader title="Escalação" />
      <TelaMontagem foco="campo" />
    </>
  );
}
