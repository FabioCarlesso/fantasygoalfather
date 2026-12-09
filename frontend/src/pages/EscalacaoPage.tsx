import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Implementação: issue #21 (mercado e escalação).
export function EscalacaoPage() {
  return (
    <>
      <PageHeader title="Escalação">Monte o seu time para a rodada.</PageHeader>
      <Placeholder>
        Em breve: campinho com a formação escolhida, escolha do capitão, banco de reservas e saldo
        de cartoletas.
      </Placeholder>
    </>
  );
}
