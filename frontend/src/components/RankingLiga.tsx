import type { ReactNode } from 'react';
import { Link } from 'react-router';
import type { LinhaRanking } from '../api/ligas';
import { useIsWeb } from '../layout/useMediaQuery';
import { formatarCartoletas, formatarPontos } from '../lib/formato';
import { AvatarIniciais } from './AvatarIniciais';
import { VariacaoPosicao } from './VariacaoPosicao';

export type TipoRanking = 'geral' | 'rodada';

interface RankingLigaProps {
  linhas: LinhaRanking[];
  tipo: TipoRanking;
  /** Rodada de referência, levada no link do time. */
  rodada: number | null;
  /** Lista também na web, para colunas estreitas. */
  compacto?: boolean;
  /** Título da coluna do total, na web (no turno ou mês, o nome dele). */
  rotuloTotal?: string;
}

/** Destaque da linha do usuário logado. */
const MINHA_LINHA = 'bg-surface-2 shadow-[inset_3px_0_0_var(--color-primary)]';

function LinkTime({
  linha,
  rodada,
  children,
}: {
  linha: LinhaRanking;
  rodada: number | null;
  children: ReactNode;
}) {
  if (linha.timeId === null) return <>{children}</>;
  return (
    <Link
      to={`/liga/times/${linha.timeId}${rodada ? `?rodada=${rodada}` : ''}`}
      className="hover:underline"
    >
      {children}
    </Link>
  );
}

function detalhe(linha: LinhaRanking, rodada: number | null): string {
  if (linha.timeId === null) return 'Ainda sem time';
  return rodada !== null && !linha.escalou
    ? `${linha.participante} · não escalou`
    : linha.participante;
}

/** Classificação da liga, geral ou da rodada: lista no celular, tabela na web. */
export function RankingLiga({
  linhas,
  tipo,
  rodada,
  compacto = false,
  rotuloTotal = 'Total',
}: RankingLigaProps) {
  const isWeb = useIsWeb();
  const geral = tipo === 'geral';
  const posicao = (l: LinhaRanking) => (geral ? l.posicaoGeral : l.posicaoRodada);
  const variacao = (l: LinhaRanking) => (geral ? l.variacaoGeral : l.variacaoRodada);
  const pontos = (l: LinhaRanking) => (geral ? l.pontosGeral : l.pontosRodada);
  const ordenadas = [...linhas].sort((a, b) => posicao(a) - posicao(b));

  if (isWeb && !compacto) {
    return (
      <div className="overflow-x-auto rounded-lg border border-border bg-surface shadow-sm">
        <table className="w-full text-left tabular-nums">
          <thead className="border-b border-border text-sm text-text-muted">
            <tr>
              <th scope="col" className="w-20 px-2 py-3 font-semibold">
                Pos.
              </th>
              <th scope="col" className="px-2 py-3 font-semibold">
                Time
              </th>
              <th scope="col" className="px-2 py-3 text-right font-semibold">
                Rodada
              </th>
              <th scope="col" className="px-2 py-3 text-right font-semibold">
                {rotuloTotal}
              </th>
              <th scope="col" className="px-2 py-3 text-right font-semibold">
                Melhor rodada
              </th>
              <th scope="col" className="px-2 py-3 text-right font-semibold">
                Patrimônio
              </th>
            </tr>
          </thead>
          <tbody>
            {ordenadas.map((l) => (
              <tr
                key={l.usuarioId}
                aria-current={l.eu || undefined}
                className={`border-t border-border first:border-t-0 ${l.eu ? MINHA_LINHA : ''}`}
              >
                <td className="px-2 py-2">
                  <span className="mr-2 font-bold">{posicao(l)}</span>
                  <VariacaoPosicao valor={variacao(l)} />
                </td>
                <td className="px-2 py-2">
                  <div className="flex items-center gap-3">
                    <AvatarIniciais nome={l.time ?? l.participante} className="size-9" />
                    <div className="min-w-0">
                      <p className="font-semibold break-words">
                        <LinkTime linha={l} rodada={rodada}>
                          {l.time ?? l.participante}
                        </LinkTime>
                      </p>
                      <p className="text-xs text-text-muted">{detalhe(l, rodada)}</p>
                    </div>
                  </div>
                </td>
                <td className={`px-2 py-2 text-right ${geral ? '' : 'font-bold'}`}>
                  {formatarPontos(l.pontosRodada)}
                </td>
                <td className={`px-2 py-2 text-right ${geral ? 'font-bold' : ''}`}>
                  {formatarPontos(l.pontosGeral)}
                </td>
                <td className="px-2 py-2 text-right">{formatarPontos(l.maiorPontuacao)}</td>
                <td className="px-2 py-2 text-right">
                  {l.patrimonio === null ? '–' : formatarCartoletas(l.patrimonio)}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    );
  }

  return (
    <ol
      aria-label="Classificação"
      className="overflow-hidden rounded-lg border border-border bg-surface shadow-sm"
    >
      {ordenadas.map((l) => (
        <li
          key={l.usuarioId}
          aria-current={l.eu || undefined}
          className={`flex min-h-touch items-center gap-3 border-t border-border px-3 py-2 first:border-t-0 ${l.eu ? MINHA_LINHA : ''}`}
        >
          <span className="flex w-8 shrink-0 flex-col items-center tabular-nums">
            <span className="font-bold">{posicao(l)}</span>
            <VariacaoPosicao valor={variacao(l)} />
          </span>
          <AvatarIniciais nome={l.time ?? l.participante} className="size-9" />
          <span className="min-w-0 flex-1">
            <span className="block truncate font-semibold">
              <LinkTime linha={l} rodada={rodada}>
                {l.time ?? l.participante}
              </LinkTime>
            </span>
            <span className="block truncate text-xs text-text-muted">{detalhe(l, rodada)}</span>
          </span>
          <span className="shrink-0 font-bold tabular-nums">{formatarPontos(pontos(l))}</span>
        </li>
      ))}
    </ol>
  );
}
