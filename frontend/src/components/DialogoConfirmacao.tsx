import { useEffect, useId, useRef, type KeyboardEvent, type ReactNode } from 'react';
import { BOTAO_PRIMARIO, BOTAO_SECUNDARIO } from './Form';

interface DialogoConfirmacaoProps {
  titulo: string;
  /** Texto do botão que confirma, com a ação ("Consolidar rodada"). */
  confirmar: string;
  /** Ação difícil de desfazer: botão em vermelho. */
  perigo?: boolean;
  onConfirmar: () => void;
  onCancelar: () => void;
  children: ReactNode;
}

/**
 * Confirmação na própria tela (nunca `window.confirm`). Renderize só enquanto estiver aberto. Começa com o foco em
 * Cancelar, prende o Tab, fecha com Esc e devolve o foco a quem o abriu.
 */
export function DialogoConfirmacao({
  titulo,
  confirmar,
  perigo = false,
  onConfirmar,
  onCancelar,
  children,
}: DialogoConfirmacaoProps) {
  const id = useId();
  const caixa = useRef<HTMLDivElement>(null);
  const cancelar = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const anterior = document.activeElement;
    cancelar.current?.focus();
    return () => {
      if (anterior instanceof HTMLElement) anterior.focus();
    };
  }, []);

  function aoTeclar(evento: KeyboardEvent) {
    if (evento.key === 'Escape') {
      evento.stopPropagation();
      onCancelar();
    } else if (evento.key === 'Tab') {
      const focaveis = caixa.current?.querySelectorAll<HTMLElement>('button, input, select');
      const primeiro = focaveis?.[0];
      const ultimo = focaveis?.[focaveis.length - 1];
      if (evento.shiftKey && document.activeElement === primeiro) {
        evento.preventDefault();
        ultimo?.focus();
      } else if (!evento.shiftKey && document.activeElement === ultimo) {
        evento.preventDefault();
        primeiro?.focus();
      }
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-bg/80 p-4">
      <div
        ref={caixa}
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={`${id}-titulo`}
        aria-describedby={`${id}-texto`}
        onKeyDown={aoTeclar}
        className="flex max-h-full w-full max-w-md flex-col gap-4 overflow-y-auto rounded-lg border border-border bg-surface p-5 shadow-md"
      >
        <h2 id={`${id}-titulo`} className="text-lg font-semibold text-text">
          {titulo}
        </h2>
        <div id={`${id}-texto`} className="flex flex-col gap-3 text-sm text-text">
          {children}
        </div>
        <div className="flex flex-wrap justify-end gap-2">
          <button ref={cancelar} type="button" className={BOTAO_SECUNDARIO} onClick={onCancelar}>
            Cancelar
          </button>
          <button
            type="button"
            className={
              perigo ? `${BOTAO_SECUNDARIO} border-danger font-bold text-danger` : BOTAO_PRIMARIO
            }
            onClick={onConfirmar}
          >
            {confirmar}
          </button>
        </div>
      </div>
    </div>
  );
}
