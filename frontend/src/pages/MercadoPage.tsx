import { JogosDaRodada } from '../components/JogosDaRodada';
import { CabecalhoMontagem } from '../escalacao/CabecalhoMontagem';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function MercadoPage() {
  return (
    <>
      <CabecalhoMontagem titulo="Mercado" />
      <JogosDaRodada recolhivel />
      <TelaMontagem foco="mercado" />
    </>
  );
}
