import { useQuery } from '@tanstack/react-query';
import { Trophy } from 'lucide-react';
import { useState } from 'react';
import {
  periodosQuery,
  rankingQuery,
  type Liga,
  type Periodo,
  type Podio,
  type TipoPeriodo,
} from '../api/ligas';
import { EstadoSessao } from '../auth/RequireAuth';
import { formatarPontos } from '../lib/formato';
import { Card } from './Card';
import { Selecao } from './Form';
import { NOME_TIPO, periodoPadrao, textoRodadas, textoSituacao } from './periodos';
import { RankingLiga } from './RankingLiga';

/** Cor da medalha: ouro para o 1º, o resto neutro. */
const MEDALHA: Record<number, string> = {
  1: 'bg-accent text-on-accent',
  2: 'bg-surface-2 text-text border border-border',
  3: 'bg-surface-2 text-text-muted',
};

function Medalha({ posicao }: { posicao: number }) {
  return (
    <span
      className={`flex size-7 shrink-0 items-center justify-center rounded-full text-xs font-bold tabular-nums ${
        MEDALHA[posicao] ?? MEDALHA[3]
      }`}
    >
      {posicao}º
    </span>
  );
}

function ListaPodio({ podio, rotulo }: { podio: Podio[]; rotulo: string }) {
  return (
    <ol aria-label={rotulo} className="flex flex-col gap-1">
      {podio.map((p) => (
        <li
          key={p.usuarioId}
          className={`flex items-center gap-3 rounded-md px-2 py-1 ${p.eu ? 'bg-surface-2 font-semibold' : ''}`}
        >
          <Medalha posicao={p.posicao} />
          <span className="min-w-0 flex-1">
            <span className="block truncate">
              {p.time ?? p.participante}
              {p.eu && ' (você)'}
            </span>
            {p.time && (
              <span className="block truncate text-xs text-text-muted">{p.participante}</span>
            )}
          </span>
          <span className="shrink-0 font-semibold tabular-nums">{formatarPontos(p.pontos)}</span>
        </li>
      ))}
    </ol>
  );
}

/** Histórico de quem venceu cada turno ou mês já encerrado. */
function Vencedores({ periodos, tipo }: { periodos: Periodo[]; tipo: TipoPeriodo }) {
  const encerrados = periodos.filter((p) => p.status === 'ENCERRADO' && p.podio.length > 0);
  const nomes = NOME_TIPO[tipo];
  return (
    <Card title={`Vencedores dos ${nomes.plural}`}>
      {encerrados.length === 0 ? (
        <p className="text-sm text-text-muted">
          Nenhum {nomes.singular.toLowerCase()} terminou ainda. O pódio de cada um fica aqui quando
          a última rodada dele for encerrada.
        </p>
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2">
          {encerrados.map((p) => (
            <li key={p.codigo} className="flex flex-col gap-2">
              <p className="flex items-center gap-2 font-semibold">
                <Trophy size={16} aria-hidden="true" className="text-accent" />
                {p.nome}
                <span className="text-xs font-normal text-text-muted">{textoRodadas(p)}</span>
              </p>
              <ListaPodio podio={p.podio} rotulo={`Pódio · ${p.nome}`} />
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

function RankingDoPeriodo({ liga, periodo }: { liga: Liga; periodo: Periodo }) {
  const ranking = useQuery(rankingQuery(liga.id, undefined, periodo.codigo));
  if (ranking.isPending) return <EstadoSessao />;
  if (ranking.isError) return <EstadoSessao erro onRetry={() => void ranking.refetch()} />;
  return (
    <RankingLiga
      linhas={ranking.data.linhas}
      tipo="geral"
      rodada={ranking.data.rodada}
      rotuloTotal={periodo.nome}
    />
  );
}

/**
 * Premiação por turno ou por mês (#28): escolha do período, situação, pódio, a classificação só com as rodadas dele
 * e o histórico de vencedores.
 */
export function PremiacaoPeriodo({ liga, tipo }: { liga: Liga; tipo: TipoPeriodo }) {
  const periodos = useQuery(periodosQuery(liga.id));
  const [codigo, setCodigo] = useState<string | undefined>();
  if (periodos.isPending) return <EstadoSessao />;
  if (periodos.isError) return <EstadoSessao erro onRetry={() => void periodos.refetch()} />;

  const nomes = NOME_TIPO[tipo];
  const lista = periodos.data.filter((p) => p.tipo === tipo);
  const atual = lista.find((p) => p.codigo === codigo) ?? periodoPadrao(lista);
  if (!atual) {
    return (
      <p className="text-sm text-text-muted">
        Os meses aparecem quando as rodadas tiverem jogos marcados: cada rodada entra no mês do seu
        primeiro jogo.
      </p>
    );
  }

  return (
    <div className="flex flex-col gap-4">
      <Selecao
        label={nomes.singular}
        value={atual.codigo}
        onChange={(e) => setCodigo(e.target.value)}
      >
        {lista.map((p) => (
          <option key={p.codigo} value={p.codigo}>
            {p.nome} · {textoRodadas(p).toLowerCase()}
          </option>
        ))}
      </Selecao>
      <section
        aria-label={`Situação · ${atual.nome}`}
        className="flex flex-col gap-3 rounded-lg border border-border bg-surface p-4 shadow-sm"
      >
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="font-display text-2xl leading-none tracking-wide">{atual.nome}</h2>
          <p className="text-sm text-text-muted">
            {textoRodadas(atual)} ·{' '}
            <span
              className={
                atual.status === 'ENCERRADO'
                  ? 'font-semibold text-success'
                  : atual.status === 'EM_ANDAMENTO'
                    ? 'font-semibold text-warning'
                    : ''
              }
            >
              {textoSituacao(atual)}
            </span>
          </p>
        </div>
        {atual.podio.length > 0 && (
          <>
            <p className="text-xs font-semibold tracking-widest text-text-muted uppercase">
              {atual.status === 'ENCERRADO' ? 'Vencedores' : 'Pódio parcial'}
            </p>
            <ListaPodio podio={atual.podio} rotulo={`Pódio · ${atual.nome}`} />
          </>
        )}
        {atual.status === 'FUTURO' && (
          <p className="text-sm text-text-muted">
            Começa na rodada {atual.rodadas[0]}: até lá, todos com 0 ponto.
          </p>
        )}
      </section>
      <RankingDoPeriodo key={atual.codigo} liga={liga} periodo={atual} />
      <Vencedores periodos={lista} tipo={tipo} />
    </div>
  );
}
