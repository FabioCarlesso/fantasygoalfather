import { API_URL, ApiError, apiFetch } from './client';

export type Papel = 'USER' | 'ADMIN';

export interface Usuario {
  id: number;
  nome: string;
  email: string;
  foto: string | null;
  papel: Papel;
}

/** Endereço que inicia o login com Google no backend (navegação de página inteira). */
export const URL_LOGIN_GOOGLE = `${API_URL}/oauth2/authorization/google`;

/** Usuário logado, ou `null` se não houver sessão (401). Outros erros são lançados. */
export async function getMe(signal?: AbortSignal): Promise<Usuario | null> {
  try {
    return await apiFetch<Usuario>('/api/me', { signal });
  } catch (erro) {
    if (erro instanceof ApiError && erro.status === 401) return null;
    throw erro;
  }
}

/** Encerra a sessão no backend. */
export function logout(): Promise<void> {
  return apiFetch<void>('/logout', { method: 'POST' });
}
