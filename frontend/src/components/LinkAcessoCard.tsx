import { Copy, MessageCircle } from 'lucide-react';
import { useState } from 'react';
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
  const [copiado, setCopiado] = useState(false);

  async function copiar() {
    try {
      await navigator.clipboard.writeText(link.url);
      setCopiado(true);
    } catch {
      setCopiado(false);
    }
  }

  return (
    <Card title={`Link de acesso de ${nome}`} className="border-primary">
      <p className="mb-3 text-sm text-text-muted">
        Mande este link para {nome}. Ele vale uma vez só, até {formatarValidade(link)}, e não
        aparece de novo: se perder, gere outro.
      </p>
      <input
        aria-label="Link de acesso"
        readOnly
        value={link.url}
        onFocus={(e) => e.target.select()}
        className="mb-3 min-h-touch w-full rounded-md border border-border bg-surface-2 px-3 font-mono text-xs text-text"
      />
      <div className="flex flex-wrap gap-2">
        <button type="button" onClick={() => void copiar()} className={BOTAO_SECUNDARIO}>
          <Copy size={18} aria-hidden="true" />
          {copiado ? 'Copiado!' : 'Copiar link'}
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
