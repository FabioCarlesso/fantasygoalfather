interface AbasProps<T extends string> {
  /** Rótulo acessível do grupo. */
  rotulo: string;
  opcoes: { valor: T; texto: string }[];
  valor: T;
  onMudar: (valor: T) => void;
}

/** Alternador em pílulas (ex.: Geral / Rodada). */
export function Abas<T extends string>({ rotulo, opcoes, valor, onMudar }: AbasProps<T>) {
  return (
    <div role="group" aria-label={rotulo} className="flex gap-2">
      {opcoes.map((o) => (
        <button
          key={o.valor}
          type="button"
          aria-pressed={o.valor === valor}
          onClick={() => onMudar(o.valor)}
          className={`min-h-touch flex-1 rounded-full border px-3 font-semibold transition-colors ${
            o.valor === valor
              ? 'border-primary bg-primary text-on-primary'
              : 'border-border bg-surface text-text hover:bg-surface-2'
          }`}
        >
          {o.texto}
        </button>
      ))}
    </div>
  );
}
