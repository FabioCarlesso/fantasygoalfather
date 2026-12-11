const decimal2 = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

/** Formata cartoletas: `C$ 100,00`. */
export function formatarCartoletas(valor: number): string {
  return `C$ ${decimal2.format(valor)}`;
}

/** Formata pontos (ou média): `7,20`. Sem valor: `–`. */
export function formatarPontos(valor: number | null | undefined): string {
  return valor == null ? '–' : decimal2.format(valor);
}

/** Formata variação com sinal: `+0,56`, `-1,20`, `0,00`. */
export function formatarVariacao(valor: number): string {
  return `${valor > 0 ? '+' : ''}${decimal2.format(valor)}`;
}
