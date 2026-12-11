import { useQuery } from '@tanstack/react-query';
import { ChevronDown } from 'lucide-react';
import { useState } from 'react';
import type { AtletaParcial, ScoutParcial, Situacao } from '../api/parciais';
import { regrasQuery } from '../api/regras';
import { useIsWeb } from '../layout/useMediaQuery';
import { formatarPontos, formatarVariacao } from '../lib/formato';
import { LinhaAtleta } from './LinhaAtleta';

const SITUACAO: Record<Situacao, string> = {
  NAO_JOGOU_AINDA: 'Não jogou ainda',
  JOGANDO: 'Jogando',
  AGUARDANDO_SCOUTS: 'Aguardando os scouts',
  JOGOU: 'Jogou',
  NAO_ENTROU: 'Não entrou em campo',
  SEM_JOGO: 'Sem jogo na rodada',
};

const dataHora = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
});

function descreverPartida({ partida }: AtletaParcial): string | null {
  if (!partida) return null;
  const { mandante, visitante, placarMandante, placarVisitante } = partida;
  if (placarMandante !== null && placarVisitante !== null) {
    return `${mandante} ${placarMandante} x ${placarVisitante} ${visitante}`;
  }
  const quando = partida.dataHora ? `, ${dataHora.format(new Date(partida.dataHora))}` : '';
  return `${mandante} x ${visitante}${quando}`;
}

function Chip({ scout }: { scout: ScoutParcial }) {
  const cor =
    scout.pontos > 0
      ? 'border-success text-success'
      : scout.pontos < 0
        ? 'border-danger text-danger'
        : 'border-border text-text-muted';
  return (
    <li
      className={`rounded-full border px-2 py-0.5 text-xs font-semibold whitespace-nowrap tabular-nums ${cor}`}
    >
      {scout.quantidade > 1 ? `${scout.quantidade} ` : ''}
      {scout.codigo} {formatarVariacao(scout.pontos)}
    </li>
  );
}

function Detalhes({ atleta }: { atleta: AtletaParcial }) {
  const { data: regras } = useQuery(regrasQuery);
  const partida = descreverPartida(atleta);
  const doScout = atleta.scouts.reduce((soma, s) => soma + s.pontos, 0);
  const anulada =
    atleta.foraDaJanela &&
    regras?.config.partidaForaDaJanela !== 'VALIDA' &&
    atleta.pontos !== null;

  return (
    <div className="flex flex-col gap-2">
      <p className="text-xs text-text-muted">
        {[SITUACAO[atleta.situacao], partida].filter(Boolean).join(' · ')}
      </p>
      {atleta.foraDaJanela && (
        <p className="text-xs font-semibold text-danger">
          {anulada ? 'Partida fora da rodada: vale 0.' : 'Partida fora da rodada.'}
        </p>
      )}
      {atleta.scouts.length > 0 && (
        <ul aria-label={`Scouts de ${atleta.apelido}`} className="flex flex-wrap gap-1">
          {atleta.scouts.map((s) => (
            <Chip key={s.codigo} scout={s} />
          ))}
        </ul>
      )}
      {atleta.posicao === 'TEC' && atleta.pontos !== null && !anulada && (
        <p className="text-xs text-text-muted tabular-nums">
          Soma dos jogadores do clube ÷ 11: {formatarPontos(atleta.pontos - doScout)}
        </p>
      )}
      {atleta.capitao && atleta.pontos !== null && regras && (
        <p className="text-xs text-text-muted tabular-nums">
          Capitão: {formatarPontos(atleta.pontos)} ×{' '}
          {regras.config.multiplicadorCapitao.toLocaleString('pt-BR')}
        </p>
      )}
    </div>
  );
}

function Atleta({ atleta }: { atleta: AtletaParcial }) {
  const isWeb = useIsWeb();
  const [aberto, setAberto] = useState(false);
  const linha = (
    <LinhaAtleta
      posicao={atleta.posicao}
      apelido={atleta.apelido}
      clube={atleta.clube}
      capitao={atleta.capitao}
    >
      {formatarPontos(atleta.pontosNoTime)}
    </LinhaAtleta>
  );

  return (
    <li className="rounded-md border border-border bg-surface">
      {isWeb ? (
        <div className="flex flex-col gap-2 px-3 py-2">
          {linha}
          <Detalhes atleta={atleta} />
        </div>
      ) : (
        <>
          <button
            type="button"
            aria-expanded={aberto}
            onClick={() => setAberto(!aberto)}
            className="flex min-h-touch w-full items-center gap-2 px-3 py-2 text-left"
          >
            <span className="min-w-0 flex-1">
              {linha}
              <span className="block text-xs text-text-muted">
                {SITUACAO[atleta.situacao]}
                {atleta.foraDaJanela && (
                  <span className="font-semibold text-danger"> · fora da rodada</span>
                )}
              </span>
            </span>
            <ChevronDown
              size={16}
              aria-hidden="true"
              className={`shrink-0 text-text-muted transition-transform ${aberto ? 'rotate-180' : ''}`}
            />
          </button>
          {aberto && (
            <div className="px-3 pb-3">
              <Detalhes atleta={atleta} />
            </div>
          )}
        </>
      )}
    </li>
  );
}

/** Atletas de um time com os pontos da rodada. Scouts: abrem ao tocar no celular, sempre abertos na web. */
export function AtletasParciais({ atletas }: { atletas: AtletaParcial[] }) {
  return (
    <ul aria-label="Atletas" className="flex flex-col gap-2">
      {atletas.map((a) => (
        <Atleta key={a.id} atleta={a} />
      ))}
    </ul>
  );
}
