import { API_URL, ApiError, apiFetch } from './client';

export type Papel = 'USER' | 'ADMIN';

export interface Usuario {
  id: number;
  nome: string;
  login: string | null;
  email: string | null;
  foto: string | null;
  papel: Papel;
  /** Já definiu senha (login com usuário e senha). */
  temSenha: boolean;
}

export interface OpcoesLogin {
  google: boolean;
}

/** Dono de um link de ativação, para a tela de criar a senha. */
export interface LinkInfo {
  nome: string;
  login: string | null;
  email: string | null;
  temSenha: boolean;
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

/** Formas de login disponíveis (o Google só se estiver configurado no backend). */
export function getOpcoesLogin(signal?: AbortSignal): Promise<OpcoesLogin> {
  return apiFetch<OpcoesLogin>('/api/auth/opcoes', { signal });
}

/** Entra com usuário (ou e-mail) e senha. 401: inválidos; 429: bloqueado por tentativas. */
export function login(usuario: string, senha: string): Promise<Usuario> {
  return apiFetch<Usuario>('/api/auth/login', { method: 'POST', json: { usuario, senha } });
}

/** Dono de um link de ativação válido (404 se o link não vale mais). */
export function consultarAtivacao(token: string, signal?: AbortSignal): Promise<LinkInfo> {
  return apiFetch<LinkInfo>(`/api/auth/ativacao?token=${encodeURIComponent(token)}`, { signal });
}

/** Define a senha pelo link e já entra. */
export function ativar(token: string, senha: string): Promise<Usuario> {
  return apiFetch<Usuario>('/api/auth/ativar', { method: 'POST', json: { token, senha } });
}

/** Troca a própria senha (`senhaAtual` só é exigida de quem já tem senha). */
export function trocarSenha(senhaAtual: string | null, novaSenha: string): Promise<void> {
  return apiFetch<void>('/api/me/senha', { method: 'POST', json: { senhaAtual, novaSenha } });
}

/** Encerra a sessão no backend. */
export function logout(): Promise<void> {
  return apiFetch<void>('/logout', { method: 'POST' });
}
