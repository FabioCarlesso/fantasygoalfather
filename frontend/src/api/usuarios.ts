import { apiFetch } from './client';
import type { Papel } from './conta';

export type Situacao = 'AGUARDANDO_ATIVACAO' | 'ATIVO' | 'DESATIVADO';

/** Participante como o painel do ADMIN enxerga. */
export interface UsuarioAdmin {
  id: number;
  nome: string;
  login: string | null;
  email: string | null;
  foto: string | null;
  papel: Papel;
  situacao: Situacao;
  temSenha: boolean;
  ultimoAcesso: string | null;
  criadoEm: string;
}

/** Link para o participante definir a senha (só aparece na resposta que o gerou). */
export interface LinkAcesso {
  url: string;
  expiraEm: string;
}

export interface UsuarioComLink {
  usuario: UsuarioAdmin;
  link: LinkAcesso;
}

/** Campos editáveis. `login` e `email` são opcionais, mas um dos dois é obrigatório. */
export interface DadosUsuario {
  nome: string;
  login: string;
  email: string;
  papel: Papel;
}

const BASE = '/api/admin/usuarios';

export function listarUsuarios(signal?: AbortSignal): Promise<UsuarioAdmin[]> {
  return apiFetch<UsuarioAdmin[]>(BASE, { signal });
}

export function criarUsuario(dados: DadosUsuario): Promise<UsuarioComLink> {
  return apiFetch<UsuarioComLink>(BASE, { method: 'POST', json: dados });
}

export function editarUsuario(id: number, dados: DadosUsuario): Promise<UsuarioAdmin> {
  return apiFetch<UsuarioAdmin>(`${BASE}/${id}`, { method: 'PUT', json: dados });
}

export function desativarUsuario(id: number): Promise<UsuarioAdmin> {
  return apiFetch<UsuarioAdmin>(`${BASE}/${id}/desativar`, { method: 'POST' });
}

export function reativarUsuario(id: number): Promise<UsuarioAdmin> {
  return apiFetch<UsuarioAdmin>(`${BASE}/${id}/reativar`, { method: 'POST' });
}

/** Novo link de ativação ou troca de senha; os anteriores deixam de valer. */
export function gerarLink(id: number): Promise<UsuarioComLink> {
  return apiFetch<UsuarioComLink>(`${BASE}/${id}/link`, { method: 'POST' });
}
