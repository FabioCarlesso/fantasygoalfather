import type { CSSProperties } from 'react';

/** Largura do popover na web (w-72), para mantê-lo dentro da tela. */
const LARGURA_POPOVER = 288;
const MARGEM = 8;

/**
 * Popover abaixo do jogador se couber; senão, acima; senão (janela baixa), o mais perto possível sem sair da tela,
 * com rolagem interna se nem assim couber. `altura` é a medida de verdade, depois da primeira pintura.
 */
export function posicaoPopover(ancora: DOMRect, altura: number): CSSProperties {
  const { innerWidth, innerHeight } = window;
  const left = Math.min(
    Math.max(ancora.left + ancora.width / 2 - LARGURA_POPOVER / 2, MARGEM),
    innerWidth - LARGURA_POPOVER - MARGEM,
  );
  const maxHeight = innerHeight - 2 * MARGEM;
  const h = Math.min(altura, maxHeight);
  let top: number;
  if (ancora.bottom + MARGEM + h <= innerHeight - MARGEM) top = ancora.bottom + MARGEM;
  else if (ancora.top - MARGEM - h >= MARGEM) top = ancora.top - MARGEM - h;
  else top = Math.max(MARGEM, innerHeight - MARGEM - h);
  return { left, top, maxHeight };
}
