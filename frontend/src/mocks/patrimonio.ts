/**
 * Patrimônio e saldo do time do usuário.
 * MOCK: a API de times e escalação (#19) vai entregar os valores reais.
 */
export interface ResumoPatrimonio {
  patrimonio: number;
  saldo: number;
}

/** Cartoletas iniciais da temporada (docs/REGRAS.md): C$ 100,00, ainda sem time escalado. */
export const PATRIMONIO_MOCK: ResumoPatrimonio = { patrimonio: 100, saldo: 100 };

export function usePatrimonio(): ResumoPatrimonio {
  return PATRIMONIO_MOCK;
}

const formatador = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

/** Formata cartoletas: `C$ 100,00`. */
export function formatarCartoletas(valor: number): string {
  return `C$ ${formatador.format(valor)}`;
}
