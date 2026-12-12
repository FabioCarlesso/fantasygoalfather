import { CabecalhoMontagem } from '../escalacao/CabecalhoMontagem';
import { TelaMontagem } from '../escalacao/TelaMontagem';

export function EscalacaoPage() {
  return (
    <>
      <CabecalhoMontagem titulo="Escalação" />
      <TelaMontagem foco="campo" />
    </>
  );
}
