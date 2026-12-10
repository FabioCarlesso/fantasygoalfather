import type { LinkAcesso } from '../api/usuarios';

const DATA_HORA: Intl.DateTimeFormatOptions = { dateStyle: 'short', timeStyle: 'short' };

export function formatarValidade(link: LinkAcesso): string {
  return new Date(link.expiraEm).toLocaleString('pt-BR', DATA_HORA);
}

/** Mensagem pronta para o WhatsApp com o link de acesso. */
export function mensagemWhatsApp(nome: string, link: LinkAcesso): string {
  return `Olá, ${nome}! Este é o seu link para criar a senha do Goalfather: ${link.url}\nEle vale uma vez só, até ${formatarValidade(link)}.`;
}
