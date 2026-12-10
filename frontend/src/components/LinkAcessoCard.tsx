import { Copy, MessageCircle } from 'lucide-react';
import { useRef, useState } from 'react';
import type { LinkAcesso } from '../api/usuarios';
import { Card } from './Card';
import { BOTAO_PRIMARIO, BOTAO_SECUNDARIO } from './Form';
import { formatarValidade, mensagemWhatsApp } from './linkAcesso';

/** Link de ativação recém-gerado, com "copiar" e "enviar no WhatsApp". Só aparece uma vez. */
export function LinkAcessoCard({
  nome,
  link,
  onFechar,
}: {
  nome: string;
  link: LinkAcesso;
  onFechar: () => void;
}) {
  const [copia, setCopia] = useState<'pendente' | 'ok' | 'manual'>('pendente');
  const campo = useRef<HTMLInputElement>(null);

  async function copiar() {
    try {
      await navigator.clipboard.writeText(link.url);
      setCopia('ok');
    } catch {
      // Sem acesso à área de transferência (navegador antigo ou sem permissão): deixa selecionado.
      campo.current?.select();
      setCopia('manual');
    }
  }

  return (
    <Card title={`Link de acesso de ${nome}`} className="border-primary">
      <p className="mb-3 text-sm text-text-muted">
        Mande este link para {nome}. Ele vale uma vez só, até {formatarValidade(link)}, e não
        aparece de novo: se perder, gere outro.
      </p>
      <input
        ref={campo}
        aria-label="Link de acesso"
        readOnly
        value={link.url}
        onFocus={(e) => e.target.select()}
        className="mb-3 min-h-touch w-full rounded-md border border-border bg-surface-2 px-3 font-mono text-xs text-text"
      />
      {copia === 'manual' && (
        <p role="status" className="mb-3 text-sm text-text-muted">
          Não deu para copiar sozinho: o link está selecionado, copie com Ctrl+C (ou segure e copie
          no celular).
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <button type="button" onClick={() => void copiar()} className={BOTAO_SECUNDARIO}>
          <Copy size={18} aria-hidden="true" />
          {copia === 'ok' ? 'Copiado!' : 'Copiar link'}
        </button>
        <a
          href={`https://wa.me/?text=${encodeURIComponent(mensagemWhatsApp(nome, link))}`}
          target="_blank"
          rel="noreferrer"
          className={BOTAO_PRIMARIO}
        >
          <MessageCircle size={18} aria-hidden="true" />
          Enviar no WhatsApp
        </a>
        <button type="button" onClick={onFechar} className={BOTAO_SECUNDARIO}>
          Fechar
        </button>
      </div>
    </Card>
  );
}
