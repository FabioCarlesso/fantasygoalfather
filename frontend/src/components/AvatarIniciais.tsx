interface AvatarIniciaisProps {
  nome: string;
  /** Tamanho e ajustes (padrão `size-10`). */
  className?: string;
}

function iniciais(nome: string): string {
  const partes = nome.trim().split(/\s+/).filter(Boolean);
  const primeira = partes[0]?.[0] ?? '?';
  const ultima = partes.length > 1 ? (partes[partes.length - 1]?.[0] ?? '') : '';
  return (primeira + ultima).toUpperCase();
}

/** Avatar de atleta ou time: só as iniciais (sem fotos nem escudos de terceiros). Decorativo. */
export function AvatarIniciais({ nome, className = 'size-10' }: AvatarIniciaisProps) {
  return (
    <span
      aria-hidden="true"
      className={`inline-flex shrink-0 items-center justify-center rounded-full border border-border bg-surface-2 text-sm font-bold text-text ${className}`}
    >
      {iniciais(nome)}
    </span>
  );
}
