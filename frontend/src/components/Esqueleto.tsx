interface EsqueletoProps {
  /** Altura de cada bloco (ex.: `h-20`). */
  alturas: string[];
}

/** Blocos cinza no lugar do conteúdo que está carregando. */
export function Esqueleto({ alturas }: EsqueletoProps) {
  return (
    <div role="status" aria-label="Carregando" className="flex flex-col gap-3">
      {alturas.map((altura, i) => (
        <div key={i} className={`animate-pulse rounded-lg bg-surface-2 ${altura}`} />
      ))}
    </div>
  );
}
