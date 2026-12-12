import { ContagemFechamento } from '../components/ContagemFechamento';
import { PageHeader } from '../components/PageHeader';
import { useMercado } from './useMercado';

/** Título de /escalacao e /mercado com a contagem do fechamento colada nele (#65). */
export function CabecalhoMontagem({ titulo }: { titulo: string }) {
  const { status, aberto, fechaEm } = useMercado();
  return (
    <PageHeader
      title={titulo}
      extra={status && <ContagemFechamento status={status} aberto={aberto} fechaEm={fechaEm} />}
    />
  );
}
