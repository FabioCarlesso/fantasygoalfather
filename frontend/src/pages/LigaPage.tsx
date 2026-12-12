import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { destaquesQuery, minhasLigasQuery, rankingQuery, type Liga } from '../api/ligas';
import { EstadoSessao } from '../auth/RequireAuth';
import { useMe } from '../auth/useMe';
import { Abas } from '../components/Abas';
import { ChaveMataMata } from '../components/ChaveMataMata';
import { DestaquesRodada } from '../components/DestaquesRodada';
import { Selecao } from '../components/Form';
import { PageHeader } from '../components/PageHeader';
import { PremiacaoPeriodo } from '../components/PremiacaoPeriodo';
import { RankingLiga, type TipoRanking } from '../components/RankingLiga';
import { SemLiga } from '../components/SemLiga';

/** Abas da classificação: temporada, rodada e os períodos de premiação (#28). */
type Aba = TipoRanking | 'turno' | 'mes';

function Classificacao({ liga }: { liga: Liga }) {
  const [aba, setAba] = useState<Aba>('geral');
  const [escolhida, setEscolhida] = useState<number | undefined>();
  // O geral é sempre o atual; a escolha da rodada só vale na aba Rodada.
  const rodadaPedida = aba === 'rodada' ? escolhida : undefined;
  const ranking = useQuery(rankingQuery(liga.id, rodadaPedida));
  const destaques = useQuery(destaquesQuery(liga.id, rodadaPedida));

  if (ranking.isPending) return <EstadoSessao />;
  if (ranking.isError) return <EstadoSessao erro onRetry={() => void ranking.refetch()} />;

  const { linhas, rodada, rodadas, temporada } = ranking.data;
  const mensal = liga.premiacaoMensal === true;
  return (
    <div className="flex flex-col gap-4">
      <Abas
        rotulo="Tipo de classificação"
        opcoes={[
          // Com quatro abas, o ano não cabe no celular.
          { valor: 'geral', texto: mensal ? 'Geral' : `Geral ${temporada}` },
          { valor: 'rodada', texto: aba === 'rodada' && rodada ? `Rodada ${rodada}` : 'Rodada' },
          { valor: 'turno', texto: 'Turno' },
          ...(mensal ? [{ valor: 'mes' as const, texto: 'Mês' }] : []),
        ]}
        valor={aba}
        onMudar={setAba}
      />
      {aba === 'turno' || aba === 'mes' ? (
        <PremiacaoPeriodo key={aba} liga={liga} tipo={aba === 'turno' ? 'TURNO' : 'MES'} />
      ) : (
        <>
          {aba === 'rodada' && rodada !== null && (
            <Selecao
              label="Rodada"
              value={rodada}
              onChange={(e) => setEscolhida(Number(e.target.value))}
            >
              {[...rodadas].reverse().map((n) => (
                <option key={n} value={n}>
                  Rodada {n}
                </option>
              ))}
            </Selecao>
          )}
          {rodada === null && (
            <p className="text-sm text-text-muted">
              Nenhuma rodada encerrada ainda: todos começam com 0 ponto.
            </p>
          )}
          <RankingLiga linhas={linhas} tipo={aba} rodada={rodada} />
          {destaques.data && <DestaquesRodada destaques={destaques.data} />}
        </>
      )}
    </div>
  );
}

export function LigaPage() {
  const { data: eu } = useMe();
  const ligas = useQuery(minhasLigasQuery);
  const [ligaId, setLigaId] = useState<number | undefined>();
  const liga = ligas.data?.find((l) => l.id === ligaId) ?? ligas.data?.[0];

  return (
    <>
      <PageHeader title="Liga">{liga?.nome ?? 'A disputa da Garela, rodada a rodada.'}</PageHeader>
      {ligas.isPending && <EstadoSessao />}
      {ligas.isError && <EstadoSessao erro onRetry={() => void ligas.refetch()} />}
      {ligas.data && ligas.data.length > 1 && (
        <div className="mb-4">
          <Selecao
            label="Escolha a liga"
            value={liga?.id}
            onChange={(e) => setLigaId(Number(e.target.value))}
          >
            {ligas.data.map((l) => (
              <option key={l.id} value={l.id}>
                {l.nome}
              </option>
            ))}
          </Selecao>
        </div>
      )}
      {ligas.data &&
        (!liga ? (
          <SemLiga />
        ) : liga.tipo === 'MATA_MATA' ? (
          <ChaveMataMata key={liga.id} liga={liga} />
        ) : (
          <Classificacao key={liga.id} liga={liga} />
        ))}
      {eu?.papel === 'ADMIN' && liga && (
        <Link
          to="/liga/gestao"
          className="mt-4 inline-flex min-h-touch items-center text-sm font-semibold text-text-muted hover:underline"
        >
          Gerenciar liga
        </Link>
      )}
    </>
  );
}
