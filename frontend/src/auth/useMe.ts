import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getMe, logout } from '../api/conta';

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

/** Sai da conta: encerra a sessão no backend e limpa o cache do usuário. */
export function useLogout() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: logout,
    onSettled: () => {
      queryClient.setQueryData(ME_QUERY_KEY, null);
    },
  });
}
