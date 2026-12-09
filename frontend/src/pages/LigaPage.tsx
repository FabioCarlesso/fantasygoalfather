import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Implementação: issues #24 (liga) e #25 (parciais).
export function LigaPage() {
  return (
    <>
      <PageHeader title="Liga">A disputa da Garela, rodada a rodada.</PageHeader>
      <Placeholder>
        Em breve: classificação geral, parciais ao vivo da rodada, mata-mata e premiação por mês e
        por turno.
      </Placeholder>
    </>
  );
}
