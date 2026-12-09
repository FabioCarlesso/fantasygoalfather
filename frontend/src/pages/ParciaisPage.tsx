import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Implementação: issue #25 (parciais ao vivo).
export function ParciaisPage() {
  return (
    <>
      <PageHeader title="Parciais">
        Acompanhe a pontuação do seu time enquanto a rodada acontece.
      </PageHeader>
      <Placeholder>
        Em breve: pontos parciais de cada atleta escalado, com os scouts da partida.
      </Placeholder>
    </>
  );
}
