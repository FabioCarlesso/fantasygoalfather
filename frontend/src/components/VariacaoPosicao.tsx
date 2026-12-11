/** Posições ganhas ou perdidas desde a rodada anterior (▲2, ▼1, =). Nada na primeira rodada. */
export function VariacaoPosicao({ valor }: { valor: number | null }) {
  if (valor === null) return null;
  if (valor === 0) {
    return (
      <span className="text-xs text-text-muted">
        <span aria-hidden="true">=</span>
        <span className="sr-only">manteve a posição</span>
      </span>
    );
  }
  const subiu = valor > 0;
  return (
    <span
      className={`text-xs font-semibold tabular-nums ${subiu ? 'text-success' : 'text-danger'}`}
    >
      <span aria-hidden="true">
        {subiu ? '▲' : '▼'}
        {Math.abs(valor)}
      </span>
      <span className="sr-only">
        {subiu ? 'subiu' : 'desceu'} {Math.abs(valor)}
      </span>
    </span>
  );
}
