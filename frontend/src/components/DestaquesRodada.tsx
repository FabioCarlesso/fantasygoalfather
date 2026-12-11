import { Crown, Flame, Users } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import type { Destaques } from '../api/ligas';
import { formatarPontos } from '../lib/formato';
import { Card } from './Card';

function Destaque({
  icone,
  titulo,
  children,
}: {
  icone: ReactNode;
  titulo: string;
  children: ReactNode;
}) {
  return (
    <div className="flex items-start gap-3">
      <span
        aria-hidden="true"
        className="flex size-10 shrink-0 items-center justify-center rounded-full bg-accent text-on-accent"
      >
        {icone}
      </span>
      <div className="min-w-0">
        <p className="text-xs font-bold tracking-wide text-accent uppercase">{titulo}</p>
        {children}
      </div>
    </div>
  );
}

/** Mito, maior pontuador e mais escalados da rodada. Sem nada para mostrar, não aparece. */
export function DestaquesRodada({ destaques }: { destaques: Destaques }) {
  const { rodada, mito, maiorPontuador, maisEscalados, timesEscalados } = destaques;
  if (!mito && !maiorPontuador && maisEscalados.length === 0) return null;
  return (
    <Card title={`Destaques da rodada ${rodada}`}>
      <div className="flex flex-col gap-4">
        {mito && (
          <Destaque icone={<Crown size={20} />} titulo={`Mito da rodada ${rodada}`}>
            <p className="font-semibold break-words">
              <Link to={`/liga/times/${mito.timeId}?rodada=${rodada}`} className="hover:underline">
                {mito.time}
              </Link>{' '}
              <span className="whitespace-nowrap tabular-nums">
                · {formatarPontos(mito.pontos)} pts
              </span>
            </p>
            <p className="text-sm text-text-muted">{mito.participante}</p>
          </Destaque>
        )}
        {maiorPontuador && (
          <Destaque icone={<Flame size={20} />} titulo="Maior pontuador">
            <p className="font-semibold break-words">
              {maiorPontuador.apelido}{' '}
              <span className="whitespace-nowrap tabular-nums">
                · {formatarPontos(maiorPontuador.pontos)} pts
              </span>
            </p>
            <p className="text-sm text-text-muted">
              {[maiorPontuador.posicao, maiorPontuador.clube].filter(Boolean).join(' · ')}
            </p>
          </Destaque>
        )}
        {maisEscalados.length > 0 && (
          <Destaque icone={<Users size={20} />} titulo="Mais escalados">
            <ul className="text-sm">
              {maisEscalados.map((a) => (
                <li key={a.atletaId}>
                  <span className="font-semibold">{a.apelido}</span>{' '}
                  <span className="text-text-muted">
                    {[a.posicao, a.clube].filter(Boolean).join(' · ')} · {a.times} de{' '}
                    {timesEscalados}
                  </span>
                </li>
              ))}
            </ul>
          </Destaque>
        )}
      </div>
    </Card>
  );
}
