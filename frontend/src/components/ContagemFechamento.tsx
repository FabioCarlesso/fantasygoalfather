import { Clock, Lock } from 'lucide-react';
import { useEffect, useState } from 'react';
import type { StatusMercado, StatusRodada } from '../api/mercado';
import { formatarDataHora, formatarRestante, urgencia } from '../lib/tempo';

interface ContagemFechamentoProps {
  status: StatusMercado;
  aberto: boolean;
  /** Fechamento no relógio deste aparelho (ms), de `useMercado`. */
  fechaEm: number | null;
}

/** Com o mercado fechado. `ABERTO` aqui é o prazo que acabou de passar. */
const SITUACAO: Record<StatusRodada, string> = {
  ABERTO: 'rodada em andamento',
  FECHADO: 'rodada em andamento',
  EM_APURACAO: 'rodada em apuração',
  CONSOLIDADA: 'rodada encerrada',
};

const COR = { normal: 'text-text', aviso: 'text-warning', perigo: 'text-danger' };

/** Contagem regressiva para o fechamento do mercado. */
export function ContagemFechamento({ status, aberto, fechaEm }: ContagemFechamentoProps) {
  const [agora, setAgora] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setAgora(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);

  if (!aberto) {
    return (
      <p className="flex items-center gap-2 text-sm font-semibold text-text-muted">
        <Lock size={18} aria-hidden="true" className="shrink-0" />
        Mercado fechado · {SITUACAO[status.status]}
      </p>
    );
  }
  const restante = fechaEm === null ? null : fechaEm - agora;
  return (
    <p
      className={`flex items-center gap-2 text-sm font-semibold tabular-nums ${COR[restante === null ? 'normal' : urgencia(restante)]}`}
    >
      <Clock size={18} aria-hidden="true" className="shrink-0" />
      {restante === null || !status.fechamentoMercado ? (
        'Mercado aberto · fechamento a definir'
      ) : (
        <span role="timer">
          Fecha em {formatarRestante(restante)} · {formatarDataHora(status.fechamentoMercado)}
        </span>
      )}
    </p>
  );
}
