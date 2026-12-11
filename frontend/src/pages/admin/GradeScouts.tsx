import { ChevronDown, ChevronUp } from 'lucide-react';
import { memo, useId, useState } from 'react';
import type { AtletaPartida } from '../../api/admin';
import type { RegraScout } from '../../api/regras';
import { useIsWeb } from '../../layout/useMediaQuery';
import { jogou, minutos, quantidade, type Edicao } from './edicaoScouts';

type Mudanca = Partial<Pick<Edicao, 'jogou' | 'minutos'>> & { scouts?: Record<string, string> };
type OnMudar = (atletaId: number, mudanca: Mudanca) => void;

interface GradeProps {
  atletas: AtletaPartida[];
  /** Scouts de jogador, na ordem das regras. */
  scouts: RegraScout[];
  edicoes: Record<number, Edicao>;
  onMudar: OnMudar;
}

/**
 * Grade atletas × scouts. Na web é uma tabela (a coluna do nome fica parada e os scouts rolam dentro dela); no
 * celular, um cartão por atleta que abre os campos dele.
 */
export function GradeScouts({ atletas, scouts, edicoes, onMudar }: GradeProps) {
  const web = useIsWeb();
  if (atletas.length === 0) {
    return <p className="text-sm text-text-muted">Este time não tem jogadores no catálogo.</p>;
  }
  if (!web) {
    return (
      <ul className="flex flex-col gap-2" aria-label="Scouts dos atletas">
        {atletas.map((a) => (
          <Cartao key={a.id} atleta={a} scouts={scouts} edicao={edicoes[a.id]} onMudar={onMudar} />
        ))}
      </ul>
    );
  }
  return (
    <div className="overflow-x-auto">
      <table className="text-sm" aria-label="Scouts dos atletas">
        <thead>
          <tr className="text-left text-xs text-text-muted">
            <th scope="col" className="sticky left-0 z-10 bg-surface p-1">
              Atleta
            </th>
            <th scope="col" className="p-1 text-center">
              Jogou
            </th>
            <th scope="col" className="p-1 text-center">
              Min
            </th>
            {scouts.map((s) => (
              <th key={s.codigo} scope="col" className="p-1 text-center">
                <abbr title={s.descricao} className="no-underline">
                  {s.codigo}
                </abbr>
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {atletas.map((a) => (
            <Linha key={a.id} atleta={a} scouts={scouts} edicao={edicoes[a.id]} onMudar={onMudar} />
          ))}
        </tbody>
      </table>
    </div>
  );
}

interface LinhaProps {
  atleta: AtletaPartida;
  scouts: RegraScout[];
  edicao?: Edicao;
  onMudar: OnMudar;
}

const CAMPO =
  'rounded-sm border bg-surface text-center text-text focus:border-primary [appearance:textfield]';

function Jogou({ atleta, edicao, onMudar }: Omit<LinhaProps, 'scouts'>) {
  return (
    <input
      type="checkbox"
      aria-label={`${atleta.apelido} jogou`}
      className="size-5 accent-primary"
      checked={jogou(atleta, edicao)}
      onChange={(e) => onMudar(atleta.id, { jogou: e.target.checked })}
    />
  );
}

function Minutos({
  atleta,
  edicao,
  onMudar,
  classe,
}: Omit<LinhaProps, 'scouts'> & { classe: string }) {
  return (
    <input
      type="number"
      inputMode="numeric"
      min={0}
      max={150}
      aria-label={`Minutos de ${atleta.apelido}`}
      className={`${CAMPO} ${classe} ${atleta.participacaoManual ? 'border-accent' : 'border-border'}`}
      value={minutos(atleta, edicao)}
      onChange={(e) =>
        onMudar(atleta.id, {
          minutos: e.target.value,
          // Quem tem minutos jogou: poupa um toque.
          ...(Number(e.target.value) > 0 ? { jogou: true } : {}),
        })
      }
    />
  );
}

function Scout({
  atleta,
  regra,
  edicao,
  onMudar,
  classe,
}: Omit<LinhaProps, 'scouts'> & {
  regra: RegraScout;
  classe: string;
}) {
  return (
    <input
      type="number"
      inputMode="numeric"
      min={0}
      max={99}
      aria-label={`${regra.descricao} de ${atleta.apelido}`}
      className={`${CAMPO} ${classe} ${
        atleta.manuais.includes(regra.codigo) ? 'border-accent' : 'border-border'
      }`}
      value={quantidade(atleta, regra.codigo, edicao)}
      onChange={(e) => onMudar(atleta.id, { scouts: { [regra.codigo]: e.target.value } })}
    />
  );
}

const Linha = memo(function Linha({ atleta, scouts, edicao, onMudar }: LinhaProps) {
  return (
    <tr className={edicao ? 'bg-surface-2' : ''}>
      <th
        scope="row"
        className={`sticky left-0 z-10 max-w-40 truncate p-1 text-left font-semibold text-text ${edicao ? 'bg-surface-2' : 'bg-surface'}`}
      >
        <span className="mr-1 text-xs font-normal text-text-muted">{atleta.posicao}</span>
        {atleta.apelido}
      </th>
      <td className="p-1 text-center">
        <Jogou atleta={atleta} edicao={edicao} onMudar={onMudar} />
      </td>
      <td className="p-1">
        <Minutos atleta={atleta} edicao={edicao} onMudar={onMudar} classe="h-9 w-12" />
      </td>
      {scouts.map((s) => (
        <td key={s.codigo} className="p-1 text-center text-text-muted">
          {s.posicoes.includes(atleta.posicao) ? (
            <Scout atleta={atleta} regra={s} edicao={edicao} onMudar={onMudar} classe="h-9 w-10" />
          ) : (
            <span aria-hidden="true">·</span>
          )}
        </td>
      ))}
    </tr>
  );
});

const Cartao = memo(function Cartao({ atleta, scouts, edicao, onMudar }: LinhaProps) {
  const [aberto, setAberto] = useState(false);
  const id = useId();
  const doAtleta = scouts.filter((s) => s.posicoes.includes(atleta.posicao));
  const resumo = [
    jogou(atleta, edicao) ? `${minutos(atleta, edicao) || '?'} min` : 'não jogou',
    ...doAtleta
      .filter((s) => Number(quantidade(atleta, s.codigo, edicao)) > 0)
      .map((s) => `${s.codigo} ${quantidade(atleta, s.codigo, edicao)}`),
  ].join(' · ');
  const Icone = aberto ? ChevronUp : ChevronDown;
  return (
    <li
      className={`rounded-md border ${edicao ? 'border-primary bg-surface-2' : 'border-border bg-surface'}`}
    >
      <div className="flex items-center gap-2 pl-3">
        <Jogou atleta={atleta} edicao={edicao} onMudar={onMudar} />
        <button
          type="button"
          aria-expanded={aberto}
          aria-controls={id}
          className="flex min-h-touch min-w-0 flex-1 items-center gap-2 py-2 pr-3 text-left"
          onClick={() => setAberto((v) => !v)}
        >
          <span className="flex min-w-0 flex-1 flex-col">
            <span className="truncate font-semibold text-text">
              <span className="mr-1 text-xs font-normal text-text-muted">{atleta.posicao}</span>
              {atleta.apelido}
            </span>
            <span className="text-xs text-text-muted">{resumo}</span>
          </span>
          <Icone size={20} aria-hidden="true" className="shrink-0 text-text-muted" />
        </button>
      </div>
      {aberto && (
        <div id={id} className="grid grid-cols-4 gap-2 border-t border-border p-3">
          <label className="flex min-w-0 flex-col gap-1 text-xs font-semibold text-text-muted">
            Min
            <Minutos
              atleta={atleta}
              edicao={edicao}
              onMudar={onMudar}
              classe="min-h-touch w-full text-base"
            />
          </label>
          {doAtleta.map((s) => (
            <label
              key={s.codigo}
              title={s.descricao}
              className="flex min-w-0 flex-col gap-1 text-xs font-semibold text-text-muted"
            >
              {s.codigo}
              <Scout
                atleta={atleta}
                regra={s}
                edicao={edicao}
                onMudar={onMudar}
                classe="min-h-touch w-full text-base"
              />
            </label>
          ))}
        </div>
      )}
    </li>
  );
});
