import { JogosDaRodada } from '../components/JogosDaRodada';
import { CabecalhoMontagem } from '../escalacao/CabecalhoMontagem';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function EscalacaoPage() {
  return (
    <>
      <CabecalhoMontagem titulo="Escalação" />
      <JogosDaRodada recolhivel />
      <TelaMontagem foco="campo" />
    </>
  );
}
