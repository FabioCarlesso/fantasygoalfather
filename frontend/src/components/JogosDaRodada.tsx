import { useQuery } from '@tanstack/react-query';
import { ChevronDown } from 'lucide-react';
import { useState } from 'react';
import { partidasRodadaQuery, type Clube, type Partida } from '../api/mercado';
import { useMercado } from '../escalacao/useMercado';
import { formatarHora } from '../lib/tempo';
import { Card } from './Card';
import { ErroCarregar } from './ErroCarregar';
import { Esqueleto } from './Esqueleto';
import { jogosPorDia } from './jogos';

function Escudo({ clube }: { clube: Clube | null }) {
  if (clube?.escudoUrl) {
    return <img src={clube.escudoUrl} alt="" className="size-6 shrink-0 object-contain" />;
  }
  return (
    <span
      aria-hidden="true"
      className="flex size-6 shrink-0 items-center justify-center rounded-full bg-surface-2 text-[9px] font-bold text-text-muted"
    >
      {clube?.abreviacao.slice(0, 3) ?? '?'}
    </span>
  );
}

/** Sigla no celular; o nome inteiro a partir de telas médias, onde cabe. */
function NomeClube({ clube, nome }: { clube: Clube | null; nome: string }) {
  if (!clube) return <span className="truncate text-text-muted">{nome}</span>;
  return (
    <span className="min-w-0 truncate font-semibold" title={nome}>
      <span className="md:hidden">{clube.abreviacao}</span>
      <span className="hidden md:inline">{nome}</span>
    </span>
  );
}

/** Placar, "x" antes do jogo, ou a situação de um jogo que não vai acontecer no horário. */
function Meio({ jogo }: { jogo: Partida }) {
  if (jogo.status === 'ADIADA' || jogo.status === 'CANCELADA') {
    return (
      <span className="rounded-sm bg-surface-2 px-1.5 py-0.5 text-[11px] font-semibold text-warning uppercase">
        {jogo.status === 'ADIADA' ? 'Adiado' : 'Cancelado'}
      </span>
    );
  }
  if (jogo.placarCasa === null || jogo.placarVisitante === null) {
    return <span className="text-sm text-text-muted">x</span>;
  }
  return (
    <span className="font-bold tabular-nums">
      {jogo.placarCasa} <span className="font-normal text-text-muted">x</span>{' '}
      {jogo.placarVisitante}
    </span>
  );
}

function LinhaJogo({ jogo }: { jogo: Partida }) {
  const casa = jogo.casa?.nome ?? 'A definir';
  const visitante = jogo.visitante?.nome ?? 'A definir';
  const aoVivo = jogo.status === 'EM_ANDAMENTO';
  return (
    <li
      aria-label={`${casa} x ${visitante}`}
      className="grid min-h-touch grid-cols-[3rem_1fr_auto_1fr] items-center gap-2 border-t border-border py-1 first:border-t-0"
    >
      <span className="text-xs text-text-muted tabular-nums">
        {aoVivo ? (
          <span className="font-bold text-danger">Ao vivo</span>
        ) : jogo.status === 'ENCERRADA' ? (
          'Fim'
        ) : jogo.dataHora ? (
          formatarHora(jogo.dataHora)
        ) : (
          '–'
        )}
      </span>
      <span className="flex min-w-0 items-center justify-end gap-2 text-right">
        <NomeClube clube={jogo.casa} nome={casa} />
        <Escudo clube={jogo.casa} />
      </span>
      <span className="flex min-w-10 justify-center">
        <Meio jogo={jogo} />
      </span>
      <span className="flex min-w-0 items-center gap-2">
        <Escudo clube={jogo.visitante} />
        <NomeClube clube={jogo.visitante} nome={visitante} />
      </span>
    </li>
  );
}

function ListaJogos({ partidas }: { partidas: Partida[] }) {
  if (partidas.length === 0) {
    return (
      <p className="text-sm text-text-muted">Os jogos desta rodada ainda não foram marcados.</p>
    );
  }
  return (
    <div className="flex flex-col gap-3">
      {jogosPorDia(partidas).map(({ dia, jogos }) => (
        <section key={dia} aria-label={dia}>
          <h3 className="mb-1 text-xs font-semibold tracking-wide text-text-muted uppercase">
            {dia}
          </h3>
          <ul>
            {jogos.map((j) => (
              <LinhaJogo key={j.id} jogo={j} />
            ))}
          </ul>
        </section>
      ))}
    </div>
  );
}

function Conteudo({ rodada }: { rodada: number }) {
  const partidas = useQuery(partidasRodadaQuery(rodada));
  if (partidas.isPending) return <Esqueleto alturas={['h-10', 'h-10', 'h-10']} />;
  if (partidas.isError) {
    return (
      <ErroCarregar
        mensagem="Não foi possível carregar os jogos da rodada."
        onTentar={() => void partidas.refetch()}
      />
    );
  }
  return <ListaJogos partidas={partidas.data} />;
}

/**
 * Jogos da rodada do mercado (a que vai fechar ou que está em andamento), por dia, com horário de Brasília e o
 * placar quando houver. `recolhivel`: começa fechado, para as telas de montagem do time.
 */
export function JogosDaRodada({ recolhivel = false }: { recolhivel?: boolean }) {
  const { status } = useMercado();
  // Recolhido, só busca os jogos quando alguém abre.
  const [aberto, setAberto] = useState(false);
  if (!status) return null;
  const titulo = `Jogos da rodada ${status.rodada}`;

  if (recolhivel) {
    return (
      <details
        className="group mb-4 rounded-lg border border-border bg-surface shadow-sm"
        onToggle={(e) => setAberto(e.currentTarget.open)}
      >
        <summary className="flex min-h-touch cursor-pointer list-none items-center justify-between gap-2 px-4 font-semibold [&::-webkit-details-marker]:hidden">
          {titulo}
          <ChevronDown
            size={18}
            aria-hidden="true"
            className="shrink-0 text-text-muted transition-transform group-open:rotate-180"
          />
        </summary>
        <div className="px-4 pb-3">{aberto && <Conteudo rodada={status.rodada} />}</div>
      </details>
    );
  }
  return (
    <Card aria-label={titulo} title={titulo}>
      <Conteudo rodada={status.rodada} />
    </Card>
  );
}
