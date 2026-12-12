import { CabecalhoMontagem } from '../escalacao/CabecalhoMontagem';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function MercadoPage() {
  return (
    <>
      <CabecalhoMontagem titulo="Mercado" />
      <TelaMontagem foco="mercado" />
    </>
  );
}
