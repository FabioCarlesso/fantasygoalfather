import { useQuery } from '@tanstack/react-query';
import { ChevronRight, Crown } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { destaquesQuery, minhasLigasQuery, rankingQuery, type Liga } from '../api/ligas';
import { EstadoSessao } from '../auth/RequireAuth';
import { Card } from '../components/Card';
import { HealthBadge } from '../components/HealthBadge';
import { JogosDaRodada } from '../components/JogosDaRodada';
import { PageHeader } from '../components/PageHeader';
import { PrazoMercado } from '../components/PrazoMercado';
import { SemLiga } from '../components/SemLiga';
import { formatarPontos } from '../lib/formato';

function Numero({
  rotulo,
  valor,
  children,
}: {
  rotulo: string;
  valor: string;
  children: ReactNode;
}) {
  return (
    <Card as="div">
      <p className="text-xs text-text-muted">{rotulo}</p>
      <p className="font-display text-2xl tabular-nums">{valor}</p>
      <p className="text-xs break-words text-text-muted">{children}</p>
    </Card>
  );
}

/** Última pontuação, posição, mito da rodada e top 3 da liga. */
function ResumoLiga({ liga }: { liga: Liga }) {
  const ranking = useQuery(rankingQuery(liga.id));
  const destaques = useQuery(destaquesQuery(liga.id));

  if (ranking.isPending) return <EstadoSessao />;
  if (ranking.isError) return <EstadoSessao erro onRetry={() => void ranking.refetch()} />;

  const { linhas, rodada, temporada } = ranking.data;
  const minha = linhas.find((l) => l.eu);
  const mito = destaques.data?.mito;

  return (
    <>
      <section aria-label="Minha situação" className="grid grid-cols-2 gap-3">
        <Numero
          rotulo="Última rodada"
          valor={rodada === null || !minha ? '–' : formatarPontos(minha.pontosRodada)}
        >
          {rodada === null
            ? 'Nenhuma rodada encerrada ainda'
            : `${minha?.time ?? 'Sem time'} · rodada ${rodada}`}
        </Numero>
        <Numero
          rotulo="Na liga"
          valor={rodada === null || !minha ? '–' : `${minha.posicaoGeral}º lugar`}
        >
          de {linhas.length} · Geral {temporada}
        </Numero>
      </section>

      {mito && (
        <Card className="flex items-center gap-3">
          <span
            aria-hidden="true"
            className="flex size-10 shrink-0 items-center justify-center rounded-full bg-accent text-on-accent"
          >
            <Crown size={20} />
          </span>
          <div className="min-w-0">
            <h2 className="text-xs font-bold tracking-wide text-accent uppercase">
              Mito da rodada {rodada}
            </h2>
            <p className="font-semibold break-words">
              <Link to={`/liga/times/${mito.timeId}?rodada=${rodada}`} className="hover:underline">
                {mito.time}
              </Link>{' '}
              · {formatarPontos(mito.pontos)} pts
            </p>
          </div>
        </Card>
      )}

      <Card>
        <div className="flex items-center justify-between gap-2">
          <h2 className="min-w-0 font-bold break-words">Liga {liga.nome}</h2>
          <Link
            to="/liga"
            className="inline-flex min-h-touch shrink-0 items-center font-semibold text-primary"
          >
            Ver ranking
            <ChevronRight size={16} aria-hidden="true" />
          </Link>
        </div>
        {rodada === null ? (
          <p className="text-sm text-text-muted">
            A classificação aparece depois da primeira rodada.
          </p>
        ) : (
          <ol aria-label="Três primeiros">
            {linhas.slice(0, 3).map((l) => (
              <li
                key={l.usuarioId}
                className="flex min-h-9 items-center gap-3 tabular-nums"
                aria-current={l.eu || undefined}
              >
                <span className="w-6 font-bold text-text-muted">{l.posicaoGeral}º</span>
                <span className="min-w-0 flex-1 truncate font-semibold">
                  {l.time ?? l.participante}
                </span>
                <span className="font-bold">{formatarPontos(l.pontosGeral)}</span>
              </li>
            ))}
          </ol>
        )}
      </Card>
    </>
  );
}

export function HomePage() {
  const ligas = useQuery(minhasLigasQuery);
  const liga = ligas.data?.[0];

  return (
    <>
      <PageHeader title="Bem-vindo ao Goalfather">O fantasy do Brasileirão da Garela.</PageHeader>
      <div className="flex max-w-2xl flex-col gap-4">
        <PrazoMercado />
        <JogosDaRodada />

        {ligas.isPending && <EstadoSessao />}
        {ligas.isError && <EstadoSessao erro onRetry={() => void ligas.refetch()} />}
        {ligas.data && (liga ? <ResumoLiga liga={liga} /> : <SemLiga />)}

        <HealthBadge />
      </div>
    </>
  );
}
