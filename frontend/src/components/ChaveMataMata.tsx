import { useQuery } from '@tanstack/react-query';
import { Check, Trophy, UserPlus } from 'lucide-react';
import {
  mataMataQuery,
  type ConfrontoMataMata,
  type FaseMataMata,
  type LadoMataMata,
  type Liga,
  type MataMata,
} from '../api/ligas';
import { EstadoSessao } from '../auth/RequireAuth';
import { formatarPontos } from '../lib/formato';
import { emPares, faseAtual, nomeFase, situacaoFase, textoMotivo, tituloFase } from './mataMata';

/** Linha dos conectores da chave. */
const LINHA = 'bg-border';
/** Linha do caminho de quem já passou. */
const LINHA_VENCEDOR = 'bg-accent';

const nomeDo = (lado: LadoMataMata) => lado.time ?? lado.participante;

/** Faixa no topo, com cara de copa: nome, formato e o momento do mata-mata. */
function CabecalhoCopa({ liga, chave }: { liga: Liga; chave: MataMata }) {
  const opcoes = liga.mataMata;
  const atual = faseAtual(chave.fases);
  const fases = chave.fases;
  const momento = !chave.sorteado
    ? 'Inscrições abertas: a chave sai quando as vagas forem preenchidas'
    : chave.campeao
      ? `Campeão: ${nomeDo(chave.campeao)}`
      : atual
        ? `${nomeFase(atual.confrontos.length)} · rodada ${atual.rodada} · ${situacaoFase(atual.status)}`
        : 'Aguardando a final';
  return (
    <div className="relative overflow-hidden rounded-xl bg-pitch p-5 text-pitch-line shadow-sm">
      {/* Marcação do campo, só de enfeite. */}
      <div
        aria-hidden="true"
        className="pointer-events-none absolute top-1/2 -right-16 size-56 -translate-y-1/2 rounded-full border-2 border-pitch-line opacity-15"
      />
      <div
        aria-hidden="true"
        className="pointer-events-none absolute inset-y-0 right-24 w-0.5 bg-pitch-line opacity-15"
      />
      <div className="relative flex items-center gap-4">
        <span className="flex size-14 shrink-0 items-center justify-center rounded-full bg-surface text-accent shadow-sm">
          <Trophy size={30} aria-hidden="true" />
        </span>
        <div className="min-w-0">
          <p className="text-xs font-semibold tracking-widest uppercase opacity-80">Mata-mata</p>
          <h2 className="font-display text-3xl leading-none tracking-wide break-words">
            {liga.nome}
          </h2>
          <p className="mt-1 text-sm opacity-90">
            {opcoes &&
              `${opcoes.vagas} times · ${fases.length || Math.log2(opcoes.vagas)} fases · rodadas ${opcoes.rodadaInicial} a ${opcoes.rodadaInicial + Math.log2(opcoes.vagas) - 1}`}
          </p>
        </div>
      </div>
      <p className="relative mt-4 rounded-md bg-surface/15 px-3 py-2 text-sm font-semibold">
        {momento}
      </p>
    </div>
  );
}

function Lado({
  lado,
  venceu,
  decidido,
}: {
  lado: LadoMataMata | null;
  venceu: boolean;
  decidido: boolean;
}) {
  if (!lado) {
    return (
      <div className="flex h-10 items-center gap-2 px-2 text-sm text-text-muted italic">
        <span className="size-5 shrink-0 rounded border border-dashed border-border" />A definir
      </div>
    );
  }
  const perdeu = decidido && !venceu;
  return (
    <div
      className={`flex h-10 items-center gap-2 border-l-4 px-2 text-sm ${
        venceu ? 'border-accent bg-surface-2 font-bold' : 'border-transparent'
      } ${perdeu ? 'text-text-muted' : 'text-text'}`}
    >
      <span
        className="flex size-5 shrink-0 items-center justify-center rounded bg-surface-2 text-[10px] font-bold text-text-muted tabular-nums"
        title="Cabeça de chave"
      >
        {lado.semente}
      </span>
      <span className="min-w-0 flex-1 leading-tight">
        <span className="block truncate" title={lado.participante}>
          {nomeDo(lado)}
          {/* Visualmente, o card já leva a etiqueta "Você". */}
          {lado.eu && <span className="sr-only"> (você)</span>}
        </span>
        {lado.pontos !== null && !lado.escalou && (
          <span className="block text-[11px] font-normal text-danger">Não escalou</span>
        )}
      </span>
      <span className="tabular-nums">{formatarPontos(lado.pontos)}</span>
      <span className="flex w-4 shrink-0 justify-center">
        {venceu && <Check size={16} aria-label="Passou" className="text-accent" />}
      </span>
    </div>
  );
}

function Confronto({ confronto }: { confronto: ConfrontoMataMata }) {
  const { a, b, vencedor } = confronto;
  const motivo = textoMotivo(confronto.motivo, confronto.criterio);
  const nome = (l: LadoMataMata | null) => (l ? nomeDo(l) : 'a definir');
  const comigo = a?.eu || b?.eu;
  return (
    <div role="listitem" aria-label={`${nome(a)} x ${nome(b)}`} className="relative w-full">
      {comigo && (
        <span
          aria-hidden="true"
          className="absolute -top-2.5 right-2 z-10 rounded-full bg-primary px-2 py-0.5 text-[10px] font-bold tracking-wider text-on-primary uppercase"
        >
          Você
        </span>
      )}
      <div
        className={`overflow-hidden rounded-lg border bg-surface shadow-sm ${
          comigo ? 'border-primary ring-1 ring-primary' : 'border-border'
        }`}
      >
        <Lado
          lado={a}
          venceu={a !== null && vencedor === a.usuarioId}
          decidido={vencedor !== null}
        />
        <div className="h-px bg-border" />
        <Lado
          lado={b}
          venceu={b !== null && vencedor === b.usuarioId}
          decidido={vencedor !== null}
        />
      </div>
      {/* Fora do fluxo: o card fica centrado na linha e os conectores batem no meio dele. */}
      {motivo && (
        <p className="absolute inset-x-0 top-full mt-1 px-1 text-[11px] leading-tight text-text-muted">
          {motivo}
        </p>
      )}
    </div>
  );
}

/**
 * Uma coluna da chave. Cada par de confrontos ocupa a mesma altura e se liga, por um colchete, ao confronto da
 * coluna seguinte, que fica centrado entre os dois.
 */
function ColunaFase({ fase, primeira }: { fase: FaseMataMata; primeira: boolean }) {
  const situacao = situacaoFase(fase.status);
  return (
    <section aria-label={tituloFase(fase)} className="flex w-68 shrink-0 snap-start flex-col">
      <header className="mb-2 px-6 text-center">
        <h3 className="font-display text-xl leading-none tracking-wide text-text">
          {nomeFase(fase.confrontos.length)}
        </h3>
        <p className="mt-1 text-xs text-text-muted">
          Rodada {fase.rodada} ·{' '}
          <span
            className={
              situacao === 'encerrada'
                ? 'font-semibold text-success'
                : situacao === 'em andamento'
                  ? 'font-semibold text-warning'
                  : ''
            }
          >
            {situacao}
          </span>
        </p>
      </header>
      <div role="list" className="flex flex-1 flex-col">
        {emPares(fase.confrontos).map((par) => (
          <div key={par[0]!.numero} className="relative flex flex-1 flex-col">
            {par.map((c) => (
              <div key={c.numero} className="relative flex min-h-36 flex-1 items-center px-6 py-9">
                {/* Entrada: vem do colchete da fase anterior. */}
                {!primeira && (
                  <span
                    aria-hidden="true"
                    className={`absolute top-1/2 left-0 h-0.5 w-6 ${LINHA}`}
                  />
                )}
                <Confronto confronto={c} />
                {/* Saída: vai para o colchete (ou para o troféu, na final). */}
                <span
                  aria-hidden="true"
                  className={`absolute top-1/2 right-0 h-0.5 w-6 ${c.vencedor !== null ? LINHA_VENCEDOR : LINHA}`}
                />
              </div>
            ))}
            {par.length === 2 && (
              <span aria-hidden="true" className={`absolute inset-y-1/4 right-0 w-0.5 ${LINHA}`} />
            )}
          </div>
        ))}
      </div>
    </section>
  );
}

/** Fim da chave: a taça e quem a levou. */
function ColunaTrofeu({ campeao }: { campeao: LadoMataMata | null }) {
  return (
    <section aria-label="Campeão" className="flex w-44 shrink-0 snap-start flex-col">
      <div className="mb-2 h-[2.6rem]" />
      <div className="relative flex flex-1 items-center pl-6">
        <span
          aria-hidden="true"
          className={`absolute top-1/2 left-0 h-0.5 w-6 ${campeao ? LINHA_VENCEDOR : LINHA}`}
        />
        <div
          className={`flex w-full flex-col items-center gap-2 rounded-xl border-2 p-4 text-center shadow-sm ${
            campeao ? 'border-accent bg-surface' : 'border-dashed border-border bg-surface'
          }`}
        >
          <span
            className={`flex size-14 items-center justify-center rounded-full ${
              campeao ? 'bg-accent text-on-accent' : 'bg-surface-2 text-text-muted'
            }`}
          >
            <Trophy size={30} aria-hidden="true" />
          </span>
          <p className="text-xs font-semibold tracking-widest text-text-muted uppercase">Campeão</p>
          <p
            className={`font-display text-2xl leading-none tracking-wide break-words ${campeao ? 'text-text' : 'text-text-muted'}`}
          >
            {campeao ? nomeDo(campeao) : 'A definir'}
          </p>
          {campeao?.eu && <p className="text-sm font-semibold text-primary">É você!</p>}
        </div>
      </div>
    </section>
  );
}

/** Antes do sorteio: as vagas, preenchidas ou livres. */
function Vagas({ liga, chave }: { liga: Liga; chave: MataMata }) {
  const vagas = liga.mataMata?.vagas ?? chave.inscritos.length;
  const livres = Math.max(0, vagas - chave.inscritos.length);
  return (
    <section aria-label="Vagas" className="flex flex-col gap-3">
      <div className="flex items-end justify-between gap-3">
        <h2 className="text-lg font-semibold text-text">
          Inscritos ({chave.inscritos.length} de {vagas})
        </h2>
        <span className="text-sm text-text-muted">
          {livres === 0
            ? 'Vagas preenchidas'
            : `${livres} ${livres === 1 ? 'vaga livre' : 'vagas livres'}`}
        </span>
      </div>
      <div
        role="progressbar"
        aria-label="Vagas preenchidas"
        aria-valuemin={0}
        aria-valuemax={vagas}
        aria-valuenow={chave.inscritos.length}
        className="h-2 overflow-hidden rounded-full bg-surface-2"
      >
        <div
          className="h-full rounded-full bg-accent transition-all"
          style={{ width: `${(chave.inscritos.length / Math.max(vagas, 1)) * 100}%` }}
        />
      </div>
      <p className="text-sm text-text-muted">
        Quando todas as vagas forem preenchidas, o administrador sorteia a chave.
        {liga.mataMata &&
          ` A 1ª fase é a rodada ${liga.mataMata.rodadaInicial}; quem fizer mais pontos na rodada passa.`}
      </p>
      <ul aria-label="Inscritos" className="grid gap-2 sm:grid-cols-2">
        {chave.inscritos.map((i, n) => (
          <li
            key={i.usuarioId}
            className={`flex items-center gap-3 rounded-lg border bg-surface p-3 shadow-sm ${
              i.eu ? 'border-primary ring-1 ring-primary' : 'border-border'
            }`}
          >
            <span className="flex size-7 shrink-0 items-center justify-center rounded-full bg-surface-2 text-xs font-bold text-text-muted">
              {n + 1}
            </span>
            <span className="min-w-0">
              <span className="block truncate font-semibold">
                {i.time ?? i.participante}
                {i.eu && ' (você)'}
              </span>
              <span className="block truncate text-xs text-text-muted">{i.participante}</span>
            </span>
          </li>
        ))}
        {Array.from({ length: livres }, (_, n) => (
          <li
            key={`livre-${n}`}
            aria-hidden="true"
            className="flex items-center gap-3 rounded-lg border-2 border-dashed border-border p-3 text-sm text-text-muted"
          >
            <UserPlus size={18} className="shrink-0" />
            Vaga livre
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Mata-mata (#29): vagas antes do sorteio; depois, a chave com os resultados de cada fase até a taça. */
export function ChaveMataMata({ liga }: { liga: Liga }) {
  const chave = useQuery(mataMataQuery(liga.id));
  if (chave.isPending) return <EstadoSessao />;
  if (chave.isError) return <EstadoSessao erro onRetry={() => void chave.refetch()} />;
  const dados = chave.data;

  return (
    <div className="flex flex-col gap-4">
      <CabecalhoCopa liga={liga} chave={dados} />
      {!dados.sorteado ? (
        <Vagas liga={liga} chave={dados} />
      ) : (
        <>
          <p className="text-xs text-text-muted md:hidden">
            Arraste para o lado para ver as próximas fases →
          </p>
          <div className="-mx-4 snap-x snap-mandatory overflow-x-auto px-4 pb-3 md:mx-0 md:px-0">
            <div className="flex min-w-max">
              {dados.fases.map((fase, i) => (
                <ColunaFase key={fase.numero} fase={fase} primeira={i === 0} />
              ))}
              <ColunaTrofeu campeao={dados.campeao} />
            </div>
          </div>
          <p className="text-xs text-text-muted">
            Cada fase é uma rodada: quem fizer mais pontos passa, e quem não escalou perde.
            Empatando, vale o desempate da liga e, por último, o melhor cabeça de chave (o número ao
            lado do nome).
          </p>
        </>
      )}
    </div>
  );
}
