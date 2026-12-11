import { PageHeader } from '../components/PageHeader';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function MercadoPage() {
  return (
    <>
      <PageHeader title="Mercado" />
      <TelaMontagem foco="mercado" />
    </>
  );
}
