export const TAMANHO_MINIMO_SENHA = 8;

/** Problema na nova senha digitada (mesma regra do backend), ou `null` se está ok. */
export function validarNovaSenha(senha: string, confirmacao: string): string | null {
  if (senha.length < TAMANHO_MINIMO_SENHA) {
    return `A senha deve ter pelo menos ${TAMANHO_MINIMO_SENHA} caracteres.`;
  }
  if (senha !== confirmacao) return 'As senhas não conferem.';
  return null;
}
