import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { statusMercadoQuery, type StatusMercado } from '../api/mercado';

/** Maior espera entre duas conferências do relógio (o `setTimeout` não aceita prazos longos). */
const ESPERA_MAXIMA_MS = 60 * 60_000;

/**
 * Estado do mercado com o fechamento no relógio deste aparelho: `fechaEm` (ms, comparável com
 * `Date.now()`) já desconta a diferença para o relógio do servidor. `aberto` vira `false` sozinho quando o
 * prazo acaba, sem esperar a próxima consulta.
 */
export function useMercado() {
  const queryClient = useQueryClient();
  const consulta = useQuery(statusMercadoQuery);
  const status: StatusMercado | undefined = consulta.data;
  // Último fechamento que já passou neste aparelho; se o ADMIN adiar o prazo, o mercado reabre.
  const [encerrado, setEncerrado] = useState<string | null>(null);

  const fechamento = status?.fechamentoMercado ?? null;
  const fechaEm =
    status && fechamento
      ? Date.parse(fechamento) - Date.parse(status.agora) + consulta.dataUpdatedAt
      : null;
  const abertoNoServidor = status?.aberto ?? false;

  useEffect(() => {
    if (!abertoNoServidor || fechaEm === null) return;
    let timer: ReturnType<typeof setTimeout>;
    const conferir = () => {
      const restante = fechaEm - Date.now();
      if (restante > 0) {
        timer = setTimeout(conferir, Math.min(restante, ESPERA_MAXIMA_MS));
      } else {
        setEncerrado(fechamento);
        void queryClient.invalidateQueries({ queryKey: statusMercadoQuery.queryKey });
      }
    };
    timer = setTimeout(conferir, Math.min(Math.max(0, fechaEm - Date.now()), ESPERA_MAXIMA_MS));
    return () => clearTimeout(timer);
  }, [abertoNoServidor, fechaEm, fechamento, queryClient]);

  return {
    consulta,
    status,
    fechaEm,
    aberto: abertoNoServidor && (fechamento === null || encerrado !== fechamento),
  };
}

export type Mercado = ReturnType<typeof useMercado>;
