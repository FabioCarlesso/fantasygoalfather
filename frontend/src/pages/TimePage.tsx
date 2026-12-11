import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, Lock } from 'lucide-react';
import { Link, useParams, useSearchParams } from 'react-router';
import { ApiError } from '../api/client';
import { timeQuery } from '../api/ligas';
import { statusMercadoQuery } from '../api/mercado';
import { parcialDoTimeQuery } from '../api/parciais';
import { regrasQuery } from '../api/regras';
import { escalacaoDoTimeQuery, type Escalacao } from '../api/times';
import { EstadoSessao } from '../auth/RequireAuth';
import { AtletasParciais } from '../components/AtletasParciais';
import { ReservasParciais } from '../components/ReservasParciais';
import { Card } from '../components/Card';
import { Selecao } from '../components/Form';
import { LinhaAtleta } from '../components/LinhaAtleta';
import { PageHeader } from '../components/PageHeader';
import { formatarCartoletas, formatarPontos } from '../lib/formato';

function EscalacaoDoTime({ escalacao }: { escalacao: Escalacao }) {
  const { data: regras } = useQuery(regrasQuery);
  const multiplicador = regras?.config.multiplicadorCapitao ?? 1;
  // Rodada fechada e ainda sem resultado: os pontos vêm das parciais.
  const emAndamento = !escalacao.mercadoAberto && escalacao.statusRodada !== 'CONSOLIDADA';
  const { data: parcial } = useQuery({
    ...parcialDoTimeQuery(escalacao.time.id),
    enabled: emAndamento,
  });
  const aoVivo = emAndamento && parcial?.rodada.rodada === escalacao.rodada ? parcial.time : null;

  return (
    <>
      <Card as="div" className="flex items-center justify-between gap-3">
        <div>
          <p className="text-xs text-text-muted">
            {aoVivo ? 'Parcial da' : 'Pontuação na'} rodada {escalacao.rodada}
          </p>
          <p className="font-display text-3xl text-primary tabular-nums">
            {formatarPontos(aoVivo ? aoVivo.pontos : escalacao.pontos)}
          </p>
        </div>
        <div className="text-right text-xs text-text-muted">
          {escalacao.esquema && <p>{escalacao.esquema}</p>}
          {escalacao.atletas.length > 0 && <p>Time: {formatarCartoletas(escalacao.custo)}</p>}
        </div>
      </Card>
      {escalacao.atletas.length === 0 ? (
        <p className="text-sm text-text-muted">Este time não escalou nesta rodada.</p>
      ) : aoVivo ? (
        <>
          <AtletasParciais atletas={aoVivo.atletas} />
          <ReservasParciais time={aoVivo} />
        </>
      ) : (
        <>
          <ul aria-label="Escalação" className="flex flex-col gap-2">
            {escalacao.atletas.map((a) => (
              <li
                key={a.id}
                className="flex min-h-touch items-center rounded-md border border-border bg-surface px-3 py-2"
              >
                <LinhaAtleta
                  posicao={a.posicao}
                  apelido={a.apelido}
                  clube={a.clube?.abreviacao ?? null}
                  capitao={a.capitao}
                >
                  {a.pontos === null
                    ? formatarCartoletas(a.precoCompra)
                    : formatarPontos(a.capitao ? a.pontos * multiplicador : a.pontos)}
                </LinhaAtleta>
              </li>
            ))}
          </ul>
          {(escalacao.reservas ?? []).length > 0 && (
            <section aria-label="Banco de reservas" className="flex flex-col gap-2">
              <h2 className="font-bold">Banco de reservas</h2>
              <ul className="flex flex-col gap-2">
                {(escalacao.reservas ?? []).map((r) => (
                  <li
                    key={r.id}
                    className="flex min-h-touch flex-col justify-center rounded-md border border-border bg-surface px-3 py-2"
                  >
                    <LinhaAtleta
                      posicao={r.posicao}
                      apelido={r.luxo ? `${r.apelido} (luxo)` : r.apelido}
                      clube={r.clube?.abreviacao ?? null}
                      capitao={false}
                    >
                      {r.pontos === null
                        ? r.preco === null
                          ? '–'
                          : formatarCartoletas(r.preco)
                        : formatarPontos(r.pontos)}
                    </LinhaAtleta>
                    {r.substituiu !== null && (
                      <p className="text-xs font-semibold text-success">
                        {r.luxo ? 'Reserva de luxo: entrou no lugar de' : 'Entrou no lugar de'}{' '}
                        {escalacao.atletas.find((a) => a.id === r.substituiu)?.apelido ??
                          'um titular'}
                      </p>
                    )}
                  </li>
                ))}
              </ul>
            </section>
          )}
        </>
      )}
    </>
  );
}

function RodadaDoTime({ timeId, rodada }: { timeId: number; rodada: number }) {
  const escalacao = useQuery({
    ...escalacaoDoTimeQuery(timeId, rodada),
    // Escalação secreta (403) ou rodada inexistente (404): repetir não adianta.
    retry: (falhas, erro) => !(erro instanceof ApiError) && falhas < 1,
  });

  if (escalacao.isPending) return <EstadoSessao />;
  if (escalacao.error instanceof ApiError && escalacao.error.status === 403) {
    return (
      <Card as="div" className="flex items-center gap-3">
        <Lock size={20} aria-hidden="true" className="shrink-0 text-text-muted" />
        <p className="text-sm">
          O mercado da rodada {rodada} está aberto: a escalação aparece quando ele fechar.
        </p>
      </Card>
    );
  }
  if (escalacao.isError) return <EstadoSessao erro onRetry={() => void escalacao.refetch()} />;
  return <EscalacaoDoTime escalacao={escalacao.data} />;
}

/** Time de qualquer participante (/liga/times/:id?rodada=N), com seletor de rodada. */
export function TimePage() {
  const timeId = Number(useParams().id);
  const [params, setParams] = useSearchParams();
  const time = useQuery(timeQuery(timeId));
  const mercado = useQuery(statusMercadoQuery);

  const atual = mercado.data?.rodada ?? 0;
  // Com o mercado aberto a escalação é secreta: começa pela última rodada encerrada.
  const padrao = Math.max(1, mercado.data?.aberto ? atual - 1 : atual);
  const rodada = Number(params.get('rodada')) || padrao;
  const rodadas = Array.from({ length: Math.max(atual, rodada) }, (_, i) => i + 1).reverse();

  return (
    <>
      <Link
        to="/liga"
        className="mb-2 inline-flex min-h-touch items-center gap-1 text-sm font-semibold text-primary"
      >
        <ArrowLeft size={16} aria-hidden="true" />
        Liga
      </Link>
      <PageHeader title={time.data?.nome ?? 'Time'}>
        {time.data && `Patrimônio: ${formatarCartoletas(time.data.patrimonio)}`}
      </PageHeader>
      {time.error instanceof ApiError && time.error.status === 404 ? (
        <p className="text-sm text-text-muted">Este time não existe.</p>
      ) : time.isError || mercado.isError ? (
        <EstadoSessao
          erro
          onRetry={() => {
            void time.refetch();
            void mercado.refetch();
          }}
        />
      ) : time.isPending || mercado.isPending ? (
        <EstadoSessao />
      ) : (
        <div className="flex max-w-2xl flex-col gap-4">
          <Selecao
            label="Rodada"
            value={rodada}
            onChange={(e) => setParams({ rodada: e.target.value }, { replace: true })}
          >
            {rodadas.map((n) => (
              <option key={n} value={n}>
                Rodada {n}
              </option>
            ))}
          </Selecao>
          <RodadaDoTime timeId={timeId} rodada={rodada} />
        </div>
      )}
    </>
  );
}
