import { useQuery } from '@tanstack/react-query';
import { Check, Trophy } from 'lucide-react';
import { mataMataQuery, type ConfrontoMataMata, type LadoMataMata, type Liga } from '../api/ligas';
import { EstadoSessao } from '../auth/RequireAuth';
import { formatarPontos } from '../lib/formato';
import { Card } from './Card';
import { textoMotivo, tituloFase } from './mataMata';

function Lado({ lado, venceu }: { lado: LadoMataMata | null; venceu: boolean }) {
  if (!lado) {
    return <p className="py-1 text-sm text-text-muted italic">A definir</p>;
  }
  return (
    <div
      className={`flex items-center gap-2 rounded-md px-2 py-1 text-sm ${lado.eu ? 'bg-surface-2' : ''}`}
    >
      <span className="w-6 shrink-0 text-xs text-text-muted tabular-nums" title="Cabeça de chave">
        {lado.semente}
      </span>
      <span className="min-w-0 flex-1">
        <span
          className={`block truncate ${venceu ? 'font-bold text-text' : 'text-text'}`}
          title={lado.participante}
        >
          {lado.time ?? lado.participante}
          {lado.eu && ' (você)'}
        </span>
        {lado.pontos !== null && !lado.escalou && (
          <span className="block text-xs text-danger">Não escalou</span>
        )}
      </span>
      <span className={`tabular-nums ${venceu ? 'font-bold text-text' : 'text-text-muted'}`}>
        {formatarPontos(lado.pontos)}
      </span>
      <span className="w-5 shrink-0">
        {venceu && <Check size={18} aria-label="Passou" className="text-success" />}
      </span>
    </div>
  );
}

function Confronto({ confronto }: { confronto: ConfrontoMataMata }) {
  const { a, b, vencedor } = confronto;
  const motivo = textoMotivo(confronto.motivo, confronto.criterio);
  const nome = (l: LadoMataMata | null) => (l ? (l.time ?? l.participante) : 'a definir');
  return (
    <li
      aria-label={`${nome(a)} x ${nome(b)}`}
      className="flex flex-col rounded-md border border-border p-1"
    >
      <Lado lado={a} venceu={a !== null && vencedor === a.usuarioId} />
      <Lado lado={b} venceu={b !== null && vencedor === b.usuarioId} />
      {motivo && <p className="px-2 pb-1 text-xs text-text-muted">{motivo}</p>}
    </li>
  );
}

/** Mata-mata (#29): inscritos antes do sorteio; depois, a chave com os resultados de cada fase. */
export function ChaveMataMata({ liga }: { liga: Liga }) {
  const chave = useQuery(mataMataQuery(liga.id));
  if (chave.isPending) return <EstadoSessao />;
  if (chave.isError) return <EstadoSessao erro onRetry={() => void chave.refetch()} />;

  const { sorteado, inscritos, fases, campeao } = chave.data;
  const opcoes = liga.mataMata;

  if (!sorteado) {
    return (
      <Card title={`Inscritos (${inscritos.length}${opcoes ? ` de ${opcoes.vagas}` : ''})`}>
        <p className="mb-3 text-sm text-text-muted">
          Quando todas as vagas forem preenchidas, o administrador sorteia a chave.
          {opcoes &&
            ` A 1ª fase é a rodada ${opcoes.rodadaInicial}; quem fizer mais pontos na rodada passa.`}
        </p>
        <ul aria-label="Inscritos" className="flex flex-col">
          {inscritos.map((i) => (
            <li key={i.usuarioId} className="border-t border-border py-2 first:border-t-0">
              <span className="block font-semibold">
                {i.time ?? i.participante}
                {i.eu && ' (você)'}
              </span>
              <span className="block text-xs text-text-muted">{i.participante}</span>
            </li>
          ))}
        </ul>
      </Card>
    );
  }

  return (
    <div className="flex flex-col gap-4">
      {campeao && (
        <p
          role="status"
          className="flex items-center gap-3 rounded-lg border border-success bg-surface p-4 font-semibold text-text shadow-sm"
        >
          <Trophy size={24} aria-hidden="true" className="shrink-0 text-warning" />
          Campeão: {campeao.time ?? campeao.participante}
          {campeao.eu && ' (você!)'}
        </p>
      )}
      <div className="grid gap-4 md:grid-flow-col md:auto-cols-fr">
        {fases.map((fase) => (
          <Card key={fase.numero} as="section" aria-label={tituloFase(fase)}>
            <h2 className="mb-3 text-base font-semibold text-text">{tituloFase(fase)}</h2>
            <ul className="flex flex-col gap-2">
              {fase.confrontos.map((c) => (
                <Confronto key={c.numero} confronto={c} />
              ))}
            </ul>
          </Card>
        ))}
      </div>
      <p className="text-xs text-text-muted">
        Cada fase é uma rodada: quem fizer mais pontos passa, e quem não escalou perde. Empatando,
        vale o desempate da liga e, por último, o melhor cabeça de chave (o número à esquerda).
      </p>
    </div>
  );
}
