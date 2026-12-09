import { PageHeader } from '../components/PageHeader';
import { Placeholder } from '../components/Placeholder';

// Implementação: issue #21 (mercado e escalação).
export function MercadoPage() {
  return (
    <>
      <PageHeader title="Mercado">
        Compre e venda jogadores com suas cartoletas antes do mercado fechar.
      </PageHeader>
      <Placeholder>
        Em breve: lista de atletas com filtros por posição e clube, preço, valorização, média e
        status (provável, dúvida, suspenso, contundido).
      </Placeholder>
    </>
  );
}
