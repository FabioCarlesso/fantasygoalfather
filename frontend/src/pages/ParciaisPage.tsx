import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import {
  parciaisQuery,
  type AtletaParcial,
  type Parciais,
  type TimeParcial,
} from '../api/parciais';
import { regrasQuery } from '../api/regras';
import { EstadoSessao } from '../auth/RequireAuth';
import { Abas } from '../components/Abas';
import { AtletasParciais } from '../components/AtletasParciais';
import { Card } from '../components/Card';
import { LegendaScouts } from '../components/LegendaScouts';
import { PageHeader } from '../components/PageHeader';
import { RankingLiga, type TipoRanking } from '../components/RankingLiga';
import { ReservasParciais } from '../components/ReservasParciais';
import { SplitView } from '../components/SplitView';
import { formatarPontos } from '../lib/formato';

const hora = new Intl.DateTimeFormat('pt-BR', { hour: '2-digit', minute: '2-digit' });

/** O capitão, ou quem herdou a braçadeira dele ao entrar no seu lugar. */
function textoCapitao(time: TimeParcial, capitao: AtletaParcial, multiplicador: number): string {
  const vezes = `×${multiplicador.toLocaleString('pt-BR')}`;
  const troca = (time.substituicoes ?? []).find((t) => t.saiu === capitao.id);
  const herdeiro = troca && (time.reservas ?? []).find((r) => r.id === troca.entrou);
  return herdeiro
    ? `Braçadeira com ${herdeiro.apelido} ${vezes} (no lugar de ${capitao.apelido})`
    : `Capitão ${capitao.apelido} ${vezes}`;
}

function MeuTime({ parciais }: { parciais: Parciais }) {
  const { data: regras } = useQuery(regrasQuery);
  const { meuTime, liga, rodada } = parciais;

  if (!meuTime) {
    return (
      <Card title="Você ainda não tem um time">
        <Link
          to="/escalacao"
          className="inline-flex min-h-touch items-center font-semibold text-primary"
        >
          Criar meu time
        </Link>
      </Card>
    );
  }

  const capitao = meuTime.atletas.find((a) => a.capitao);
  const posicao = liga?.linhas.find((l) => l.eu)?.posicaoRodada;
  return (
    <div className="flex flex-col gap-4">
      <Card>
        <h2 className="text-sm break-words text-text-muted">
          {meuTime.nome} · {rodada.emAndamento ? 'parcial' : 'final'} da rodada {rodada.rodada}
        </h2>
        <p className="font-display text-3xl text-primary tabular-nums">
          {formatarPontos(meuTime.pontos)}
        </p>
        {meuTime.atletas.length > 0 && (
          <p className="text-sm text-text-muted">
            {[
              `${meuTime.jogaram} de ${meuTime.atletas.length} jogaram`,
              capitao &&
                regras &&
                textoCapitao(meuTime, capitao, regras.config.multiplicadorCapitao),
              posicao && `${posicao}º na rodada`,
            ]
              .filter(Boolean)
              .join(' · ')}
          </p>
        )}
      </Card>
      {meuTime.atletas.length === 0 ? (
        <p className="text-sm text-text-muted">Você não escalou nesta rodada: seu time soma 0.</p>
      ) : (
        <>
          <AtletasParciais atletas={meuTime.atletas} />
          <ReservasParciais time={meuTime} />
        </>
      )}
    </div>
  );
}

function LigaParcial({ parciais }: { parciais: Parciais }) {
  const [aba, setAba] = useState<TipoRanking>('rodada');
  const { liga, rodada } = parciais;
  if (!liga) return null;
  return (
    <section aria-label={`Liga ${liga.nome}`} className="flex flex-col gap-3">
      <h2 className="font-bold break-words">
        Liga {liga.nome}
        {rodada.emAndamento && ' (parcial)'}
      </h2>
      <Abas
        rotulo="Tipo de classificação"
        opcoes={[
          { valor: 'rodada', texto: 'Rodada' },
          { valor: 'geral', texto: 'Geral' },
        ]}
        valor={aba}
        onMudar={setAba}
      />
      <RankingLiga linhas={liga.linhas} tipo={aba} rodada={rodada.rodada} compacto />
    </section>
  );
}

/** Parciais da rodada: meu time, a liga e a legenda. Com a rodada em andamento, atualiza sozinha. */
export function ParciaisPage() {
  const parciais = useQuery(parciaisQuery);
  const dados = parciais.data;
  const rodada = dados?.rodada;

  return (
    <>
      <PageHeader title="Parciais">
        {rodada?.emAndamento
          ? `Rodada ${rodada.rodada} em andamento${
              rodada.atualizadoEm
                ? ` · apurada às ${hora.format(new Date(rodada.atualizadoEm))}`
                : ''
            }`
          : rodada?.rodada
            ? `Resultado da rodada ${rodada.rodada}, a última encerrada.`
            : 'Acompanhe a pontuação do seu time enquanto a rodada acontece.'}
      </PageHeader>
      {parciais.isPending && <EstadoSessao />}
      {!dados && parciais.isError && <EstadoSessao erro onRetry={() => void parciais.refetch()} />}
      {dados && parciais.isError && (
        <p role="status" className="mb-3 text-sm text-danger">
          Sem conexão: mostrando os últimos pontos recebidos.
        </p>
      )}
      {dados &&
        (dados.rodada.rodada === null ? (
          <Card title="Nenhuma rodada em andamento">
            <p className="text-sm text-text-muted">
              As parciais aparecem quando o mercado da primeira rodada fechar.
            </p>
          </Card>
        ) : (
          <>
            {dados.rodada.emAndamento && (
              <p className="mb-3 text-xs text-text-muted">
                Os pontos de cada partida entram depois que ela termina.
              </p>
            )}
            <SplitView
              primaryLabel="Meu time"
              secondaryLabel="Liga e legenda"
              primary={<MeuTime parciais={dados} />}
              secondary={
                <div className="flex flex-col gap-4">
                  <LigaParcial parciais={dados} />
                  <LegendaScouts />
                </div>
              }
            />
          </>
        ))}
    </>
  );
}
