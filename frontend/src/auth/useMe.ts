import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query';
import { ativar, getMe, getOpcoesLogin, login, logout } from '../api/conta';

export const ME_QUERY_KEY = ['me'] as const;

/** Usuário logado (`null` sem sessão). Compartilhado por guardas, login e menu do usuário. */
export function useMe() {
  return useQuery({
    queryKey: ME_QUERY_KEY,
    queryFn: ({ signal }) => getMe(signal),
    retry: false,
    staleTime: 5 * 60_000,
  });
}

/** Formas de login disponíveis (o botão do Google só aparece se o backend tiver o Google). */
export function useOpcoesLogin() {
  return useQuery({
    queryKey: ['auth', 'opcoes'],
    queryFn: ({ signal }) => getOpcoesLogin(signal),
    staleTime: Infinity,
  });
}

/** Time e rascunho são de quem estava logado: o próximo a entrar neste aparelho não pode vê-los. */
function esquecerTime(queryClient: QueryClient) {
  queryClient.removeQueries({ queryKey: ['times'] });
  queryClient.removeQueries({ queryKey: ['rascunho'] });
}

/** Entra com usuário e senha e guarda o usuário logado no cache. */
export function useLogin() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ usuario, senha }: { usuario: string; senha: string }) => login(usuario, senha),
    onSuccess: (usuario) => {
      esquecerTime(queryClient);
      queryClient.setQueryData(ME_QUERY_KEY, usuario);
    },
  });
}

/** Define a senha pelo link de ativação e já entra. */
export function useAtivar() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ token, senha }: { token: string; senha: string }) => ativar(token, senha),
    onSuccess: (usuario) => {
      esquecerTime(queryClient);
      queryClient.setQueryData(ME_QUERY_KEY, usuario);
    },
  });
}

/** Sai da conta: encerra a sessão no backend e limpa o cache do usuário. */
export function useLogout() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: logout,
    onSettled: () => {
      queryClient.setQueryData(ME_QUERY_KEY, null);
      esquecerTime(queryClient);
    },
  });
}
