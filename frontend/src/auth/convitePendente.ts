/**
 * Convite de liga aberto sem login. O destino do login fica no estado da rota, mas ele se perde na ida e volta do
 * Google e na ativação da conta (que abre outra aba): por isso o caminho do convite também fica no
 * `localStorage`, até a tela dele abrir com alguém logado.
 */
const CHAVE = 'goalfather:convite';
const PREFIXO = '/liga/convite/';

/** Guarda o caminho, se for o de um convite. */
export function guardarConvitePendente(caminho: string): void {
  if (!caminho.startsWith(PREFIXO)) return;
  try {
    localStorage.setItem(CHAVE, caminho);
  } catch {
    // Sem armazenamento (navegação privada): resta o estado da rota.
  }
}

export function lerConvitePendente(): string | null {
  try {
    const caminho = localStorage.getItem(CHAVE);
    return caminho?.startsWith(PREFIXO) ? caminho : null;
  } catch {
    return null;
  }
}

export function limparConvitePendente(): void {
  try {
    localStorage.removeItem(CHAVE);
  } catch {
    // Nada guardado.
  }
}
