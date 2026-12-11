import { skipToken, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback } from 'react';
import type { Escalacao } from '../api/times';
import { rascunhoVale, type Rascunho } from './rascunho';

export const RASCUNHO_QUERY_KEY = ['rascunho'] as const;

/**
 * Rascunho da escalação, guardado no cache do react-query: sobrevive à navegação entre /mercado e
 * /escalacao e é o mesmo no cabeçalho. `null` enquanto o participante não mudou nada (ou se o que
 * estava guardado é de outro time ou rodada).
 */
export function useRascunho(escalacao: Escalacao | undefined) {
  const queryClient = useQueryClient();
  const { data } = useQuery<Rascunho | null>({
    queryKey: RASCUNHO_QUERY_KEY,
    queryFn: skipToken,
    staleTime: Infinity,
    gcTime: Infinity,
  });
  const gravar = useCallback(
    (rascunho: Rascunho | null) => {
      queryClient.setQueryData<Rascunho | null>(RASCUNHO_QUERY_KEY, rascunho);
    },
    [queryClient],
  );
  const ler = useCallback(
    () => queryClient.getQueryData<Rascunho | null>(RASCUNHO_QUERY_KEY) ?? null,
    [queryClient],
  );
  const rascunho = data && escalacao && rascunhoVale(data, escalacao) ? data : null;
  return { rascunho, gravar, ler };
}
