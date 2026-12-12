import { ArrowLeftRight, Crown, Trash2, X } from 'lucide-react';
import { useEffect, useId, useRef, type CSSProperties, type KeyboardEvent } from 'react';
import type { AtletaMercado } from '../api/mercado';
import { AvatarIniciais } from '../components/AvatarIniciais';
import { StatusBadge } from '../components/StatusBadge';
import { formatarCartoletas } from '../lib/formato';
import type { AtletaRascunho } from './rascunho';

/** Mensagem do validador sobre o atleta: erro (impede salvar) ou aviso. */
export interface MensagemAtleta {
  texto: string;
  erro: boolean;
}

interface MenuAtletaProps {
  atleta: AtletaRascunho;
  /** O que o mercado sabe do atleta agora (para o confronto), se ele está à venda. */
  doMercado: AtletaMercado | undefined;
  capitao: boolean;
  /** O técnico não pode ser capitão: a opção some. */
  podeSerCapitao: boolean;
  /** Texto do multiplicador do capitão ("1,5"). */
  multiplicador: string;
  mensagens: MensagemAtleta[];
  /** Celular: folha que sobe de baixo. Web: popover junto do jogador tocado. */
  formato: 'folha' | 'popover';
  /** Posição do jogador tocado na tela, para o popover. */
  ancora: DOMRect | null;
  onCapitao: () => void;
  onRemover: () => void;
  onTrocar: () => void;
  onFechar: () => void;
}

/** Largura do popover na web (w-72), para mantê-lo dentro da tela. */
const LARGURA_POPOVER = 288;
/** Altura aproximada do popover: abaixo do jogador se couber; senão, acima. */
const ALTURA_POPOVER = 300;
const MARGEM = 8;

function posicaoPopover(ancora: DOMRect): CSSProperties {
  const left = Math.min(
    Math.max(ancora.left + ancora.width / 2 - LARGURA_POPOVER / 2, MARGEM),
    window.innerWidth - LARGURA_POPOVER - MARGEM,
  );
  return ancora.bottom + MARGEM + ALTURA_POPOVER <= window.innerHeight
    ? { left, top: ancora.bottom + MARGEM }
    : { left, bottom: window.innerHeight - ancora.top + MARGEM };
}

const ACAO =
  'flex min-h-touch w-full items-center gap-3 rounded-md px-3 text-left font-semibold transition-colors hover:bg-surface-2';

/**
 * Ações rápidas do jogador escalado (#62): capitão, remover e trocar. Renderize só enquanto estiver aberto. Começa
 * com o foco na primeira ação, prende o Tab, fecha com Esc ou com toque fora e devolve o foco ao jogador.
 */
export function MenuAtleta({
  atleta,
  doMercado,
  capitao,
  podeSerCapitao,
  multiplicador,
  mensagens,
  formato,
  ancora,
  onCapitao,
  onRemover,
  onTrocar,
  onFechar,
}: MenuAtletaProps) {
  const id = useId();
  const caixa = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const anterior = document.activeElement;
    caixa.current?.querySelector<HTMLElement>('[data-acao]')?.focus();
    return () => {
      // Quem foi removido já não está na tela: o foco fica onde o navegador puser.
      if (anterior instanceof HTMLElement && anterior.isConnected) anterior.focus();
    };
  }, []);

  // O popover fica preso à posição do jogador: se a página rolar ou mudar de tamanho, fecha.
  useEffect(() => {
    if (formato !== 'popover') return;
    window.addEventListener('scroll', onFechar, { passive: true });
    window.addEventListener('resize', onFechar);
    return () => {
      window.removeEventListener('scroll', onFechar);
      window.removeEventListener('resize', onFechar);
    };
  }, [formato, onFechar]);

  function aoTeclar(evento: KeyboardEvent) {
    if (evento.key === 'Escape') {
      evento.stopPropagation();
      onFechar();
    } else if (evento.key === 'Tab') {
      const focaveis = caixa.current?.querySelectorAll<HTMLElement>('button');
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

  const confronto = doMercado?.confronto;
  const resumo = [
    atleta.clube?.abreviacao ?? 'sem clube',
    atleta.posicao,
    atleta.preco === null ? 'sem preço' : formatarCartoletas(atleta.preco),
    confronto && `vs ${confronto.adversario.abreviacao} (${confronto.mandante ? 'casa' : 'fora'})`,
  ]
    .filter(Boolean)
    .join(' · ');

  const popover = formato === 'popover' && ancora !== null;
  return (
    <div className="fixed inset-0 z-50">
      <div
        aria-hidden="true"
        data-testid="fundo-menu-atleta"
        className={`absolute inset-0 ${popover ? '' : 'bg-bg/80'}`}
        onClick={onFechar}
      />
      <div
        ref={caixa}
        role="dialog"
        aria-modal="true"
        aria-labelledby={`${id}-titulo`}
        onKeyDown={aoTeclar}
        style={popover ? posicaoPopover(ancora) : undefined}
        className={`absolute flex flex-col gap-3 border border-border bg-surface p-4 shadow-md ${
          popover
            ? 'w-72 rounded-lg'
            : 'inset-x-0 bottom-0 max-h-[85dvh] overflow-y-auto rounded-t-lg pb-[max(1rem,env(safe-area-inset-bottom))]'
        }`}
      >
        <div className="flex items-start gap-3">
          <AvatarIniciais nome={atleta.apelido} className="size-11 shrink-0" />
          <div className="flex min-w-0 flex-1 flex-col gap-1">
            <h2 id={`${id}-titulo`} className="truncate font-bold text-text">
              {atleta.apelido}
              {capitao && <span className="text-accent"> (capitão)</span>}
            </h2>
            <p className="text-xs text-text-muted tabular-nums">{resumo}</p>
            <StatusBadge status={atleta.status} />
          </div>
          <button
            type="button"
            aria-label="Fechar"
            className="-m-2 flex size-11 shrink-0 items-center justify-center rounded-full text-text-muted hover:bg-surface-2"
            onClick={onFechar}
          >
            <X size={20} aria-hidden="true" />
          </button>
        </div>

        {mensagens.map(({ texto, erro }) => (
          <p key={texto} className={`text-xs ${erro ? 'text-danger' : 'text-warning'}`}>
            {texto}
          </p>
        ))}

        <div className="flex flex-col gap-1">
          {podeSerCapitao && (
            <button
              type="button"
              data-acao
              aria-pressed={capitao}
              className={`${ACAO} text-text`}
              onClick={onCapitao}
            >
              <Crown size={20} aria-hidden="true" className="text-accent" />
              {capitao ? 'Tirar braçadeira' : `Tornar capitão (×${multiplicador})`}
            </button>
          )}
          <button type="button" data-acao className={`${ACAO} text-text`} onClick={onTrocar}>
            <ArrowLeftRight size={20} aria-hidden="true" />
            Trocar
          </button>
          <button type="button" data-acao className={`${ACAO} text-danger`} onClick={onRemover}>
            <Trash2 size={20} aria-hidden="true" />
            Remover do time
          </button>
        </div>
      </div>
    </div>
  );
}
