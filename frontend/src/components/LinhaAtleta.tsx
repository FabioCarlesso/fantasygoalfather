import type { ReactNode } from 'react';
import type { Posicao } from '../api/regras';

interface LinhaAtletaProps {
  posicao: Posicao;
  apelido: string;
  clube: string | null;
  capitao: boolean;
  /** Pontos, preço... à direita. */
  children: ReactNode;
}

/** Atleta de um time numa linha: posição, nome, clube e o selo de capitão. */
export function LinhaAtleta({ posicao, apelido, clube, capitao, children }: LinhaAtletaProps) {
  return (
    <span className="flex w-full items-center gap-2">
      <span className="w-9 shrink-0 text-xs font-bold text-text-muted">{posicao}</span>
      <span className="min-w-0 flex-1 truncate">
        <span className="font-semibold">{apelido}</span>{' '}
        <span className="text-xs text-text-muted">{clube}</span>
      </span>
      {capitao && (
        <span
          title="Capitão"
          className="flex size-5 shrink-0 items-center justify-center rounded-full bg-accent text-xs font-bold text-on-accent"
        >
          <span aria-hidden="true">C</span>
          <span className="sr-only">Capitão</span>
        </span>
      )}
      <span className="shrink-0 text-right font-bold tabular-nums">{children}</span>
    </span>
  );
}
