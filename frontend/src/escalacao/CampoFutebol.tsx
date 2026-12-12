import type { Posicao } from '../api/regras';
import { AvatarIniciais } from '../components/AvatarIniciais';
import { formatarCartoletas, formatarPontos } from '../lib/formato';
import type { AtletaRascunho } from './rascunho';
import { TECNICO } from './validador';

interface CampoFutebolProps {
  vagas: Record<Posicao, number>;
  escalados: AtletaRascunho[];
  capitaoId: number | null;
  /** Mercado fechado: nada responde ao toque. */
  somenteLeitura: boolean;
  /** Atletas com erro (anel vermelho). */
  atletasComErro: ReadonlySet<number>;
  /** Posições cujas vagas vazias o backend apontou como erro. */
  vagasComErro: ReadonlySet<Posicao>;
  onVaga: (posicao: Posicao) => void;
  /** Toque num jogador: abre o menu de ações (#62) junto dele. */
  onAtleta: (id: number, ancora: DOMRect) => void;
}

interface Vaga {
  posicao: Posicao;
  indice: number;
}

/** Linhas do campo, do ataque para o gol. Os laterais ficam nas pontas da defesa. */
function linhas(vagas: Record<Posicao, number>): Vaga[][] {
  const todas = (posicao: Posicao): Vaga[] =>
    Array.from({ length: vagas[posicao] }, (_, indice) => ({ posicao, indice }));
  const laterais = todas('LAT');
  const meio = Math.ceil(laterais.length / 2);
  return [
    todas('ATA'),
    todas('MEI'),
    [...laterais.slice(0, meio), ...todas('ZAG'), ...laterais.slice(meio)],
    [...todas('GOL'), ...todas(TECNICO)],
  ];
}

// `flex-1 min-w-0` divide a linha por igual: 5 jogadores cabem em 360 px sem rolagem.
const SLOT = 'flex min-h-touch min-w-0 max-w-20 flex-1 flex-col items-center gap-1 text-pitch-line';

/** Campo com uma vaga para cada atleta do esquema. */
export function CampoFutebol({
  vagas,
  escalados,
  capitaoId,
  somenteLeitura,
  atletasComErro,
  vagasComErro,
  onVaga,
  onAtleta,
}: CampoFutebolProps) {
  function slot({ posicao, indice }: Vaga) {
    const chave = `${posicao}-${indice}`;
    const atleta = escalados.filter((a) => a.posicao === posicao)[indice];

    if (!atleta) {
      const erro = vagasComErro.has(posicao);
      return (
        <button
          key={chave}
          type="button"
          className={SLOT}
          disabled={somenteLeitura}
          aria-label={`Escolher ${posicao}${erro ? ' (vaga com erro)' : ''}`}
          onClick={() => onVaga(posicao)}
        >
          <span
            className={`flex size-11 items-center justify-center rounded-full border-2 border-dashed text-xs font-bold ${
              erro ? 'border-danger ring-2 ring-danger' : 'border-pitch-line'
            }`}
          >
            {posicao}
          </span>
          <span className="max-w-full truncate text-xs">Vazio</span>
        </button>
      );
    }

    const capitao = atleta.id === capitaoId;
    const erro = atletasComErro.has(atleta.id);
    const anel = erro ? 'ring-4 ring-danger' : capitao ? 'ring-4 ring-accent' : '';
    const conteudo = (
      <>
        <span className="relative">
          <AvatarIniciais nome={atleta.apelido} className={`size-11 ${anel}`} />
          {capitao && (
            <span
              aria-hidden="true"
              className="absolute -top-1 -right-1 flex size-5 items-center justify-center rounded-full bg-accent text-xs font-bold text-on-accent"
            >
              C
            </span>
          )}
        </span>
        <span className="max-w-full truncate text-xs font-bold">{atleta.apelido}</span>
        <span className="max-w-full truncate text-xs tabular-nums">
          {atleta.pontos !== null
            ? `${formatarPontos(atleta.pontos)} pts`
            : atleta.preco === null
              ? 'sem preço'
              : formatarCartoletas(atleta.preco)}
        </span>
      </>
    );

    if (somenteLeitura) {
      return (
        <div
          key={chave}
          role="img"
          aria-label={`${atleta.apelido}, ${posicao}${capitao ? ', capitão' : ''}${erro ? ', com erro' : ''}`}
          className={SLOT}
        >
          {conteudo}
        </div>
      );
    }
    return (
      <button
        key={chave}
        type="button"
        className={SLOT}
        aria-haspopup="dialog"
        aria-label={`Ações de ${atleta.apelido}${capitao ? ' (capitão)' : ''}${erro ? ' (com erro)' : ''}`}
        onClick={(evento) => onAtleta(atleta.id, evento.currentTarget.getBoundingClientRect())}
      >
        {conteudo}
      </button>
    );
  }

  return (
    <div
      role="group"
      aria-label="Campo"
      className="relative flex flex-col gap-4 overflow-hidden rounded-lg border-2 border-pitch-line bg-pitch px-1 py-4"
    >
      <div
        aria-hidden="true"
        className="absolute inset-x-0 top-1/2 border-t-2 border-pitch-line opacity-30"
      />
      <div
        aria-hidden="true"
        className="absolute top-1/2 left-1/2 size-20 -translate-1/2 rounded-full border-2 border-pitch-line opacity-30"
      />
      {linhas(vagas).map((linha, i) => (
        <div key={i} className="relative flex justify-evenly">
          {linha.map(slot)}
        </div>
      ))}
    </div>
  );
}
