import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback, useState, type FormEvent } from 'react';
import { useParams } from 'react-router';
import {
  ADMIN_KEY,
  devolverResultado,
  marcarPronta,
  partidaAdminQuery,
  reprocessarPartida,
  salvarResultado,
  salvarScouts,
  type LinhaScouts,
  type PartidaAdmin,
  type StatusPartida,
} from '../../api/admin';
import { mensagemDeErro } from '../../api/client';
import { regrasQuery } from '../../api/regras';
import { Card } from '../../components/Card';
import { DialogoConfirmacao } from '../../components/DialogoConfirmacao';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo, Selecao } from '../../components/Form';
import { PageHeader } from '../../components/PageHeader';
import { EstadoConsulta, Etiqueta, ResultadoCiclo, Voltar } from './comum';
import { linhaAlterada, type Edicao } from './edicaoScouts';
import { GradeScouts } from './GradeScouts';
import { dataHora, deCampoData, paraCampoData, SITUACAO_PARTIDA, STATUS_PARTIDA } from './textos';

/** Partida no painel do ADMIN: placar, status e a grade de scouts. */
export function PartidaAdminPage() {
  const id = Number(useParams().id);
  const partida = useQuery(partidaAdminQuery(id));

  if (!partida.data) {
    return (
      <>
        <Voltar para="/admin/rodada">Rodada</Voltar>
        <PageHeader title="Partida" />
        <EstadoConsulta erro={partida.error} onTentar={() => void partida.refetch()} />
      </>
    );
  }
  return <Partida key={id} partida={partida.data} />;
}

type Salvar = () => Promise<PartidaAdmin>;

function Partida({ partida: p }: { partida: PartidaAdmin }) {
  const queryClient = useQueryClient();
  const salvar = useMutation({
    mutationFn: (executar: Salvar) => executar(),
    onSuccess: (nova) => {
      queryClient.setQueryData(partidaAdminQuery(p.id).queryKey, nova);
      void queryClient.invalidateQueries({ queryKey: [...ADMIN_KEY, 'ciclo'] });
    },
  });
  const situacao = SITUACAO_PARTIDA[p.situacao];

  return (
    <>
      <Voltar para={`/admin/rodada?rodada=${p.rodada}`}>Rodada {p.rodada}</Voltar>
      <PageHeader title={`${p.casa.nome} x ${p.visitante.nome}`}>
        {dataHora(p.dataHora)} · {STATUS_PARTIDA[p.status]}
        {p.placarCasa != null && ` · ${p.placarCasa} x ${p.placarVisitante}`}
      </PageHeader>
      <div className="flex flex-col gap-4">
        <div className="flex flex-wrap gap-1">
          <Etiqueta classe={situacao.classe}>{situacao.texto}</Etiqueta>
          {!p.naApi && <Etiqueta>Fora da API-Football</Etiqueta>}
          {p.resultadoManual && <Etiqueta>Resultado manual</Etiqueta>}
          {p.scoutsManuais && <Etiqueta>Scouts manuais</Etiqueta>}
        </div>
        {p.statusRodada === 'CONSOLIDADA' && (
          <p className="rounded-lg border border-warning bg-surface p-4 text-sm text-text shadow-sm">
            A rodada {p.rodada} já foi consolidada. Depois de corrigir, reprocesse a partida para os
            pontos mudarem, e avise o grupo. Só dá enquanto o mercado da rodada seguinte está
            aberto.
          </p>
        )}
        {salvar.isError && (
          <Aviso tipo="erro">{mensagemDeErro(salvar.error, 'Não foi possível salvar.')}</Aviso>
        )}
        <CartaoResultado
          key={`${p.status} ${p.placarCasa} ${p.placarVisitante} ${p.dataHora}`}
          partida={p}
          pendente={salvar.isPending}
          onSalvar={salvar.mutate}
        />
        <CartaoScouts
          partida={p}
          pendente={salvar.isPending}
          onSalvar={(linhas, aoSalvar) =>
            salvar.mutate(() => salvarScouts(p.id, linhas), { onSuccess: aoSalvar })
          }
        />
        <CartaoApuracao partida={p} pendente={salvar.isPending} onSalvar={salvar.mutate} />
      </div>
    </>
  );
}

function CartaoResultado({
  partida: p,
  pendente,
  onSalvar,
}: {
  partida: PartidaAdmin;
  pendente: boolean;
  onSalvar: (executar: Salvar) => void;
}) {
  const [status, setStatus] = useState<StatusPartida>(p.status);
  const [casa, setCasa] = useState(p.placarCasa?.toString() ?? '');
  const [visitante, setVisitante] = useState(p.placarVisitante?.toString() ?? '');
  const [quando, setQuando] = useState(paraCampoData(p.dataHora));
  const comPlacar = status === 'ENCERRADA' || status === 'EM_ANDAMENTO';

  function enviar(evento: FormEvent) {
    evento.preventDefault();
    const placar = (texto: string) => (comPlacar && texto !== '' ? Number(texto) : null);
    onSalvar(() =>
      salvarResultado(p.id, {
        status,
        placarCasa: placar(casa),
        placarVisitante: placar(visitante),
        // Só se mudou: o campo não tem segundos.
        ...(quando !== paraCampoData(p.dataHora) ? { dataHora: deCampoData(quando) } : {}),
      }),
    );
  }

  return (
    <Card title="Resultado">
      <form onSubmit={enviar} className="flex flex-col gap-4">
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <Selecao
            label="Status"
            value={status}
            onChange={(e) => setStatus(e.target.value as StatusPartida)}
          >
            {Object.entries(STATUS_PARTIDA).map(([valor, texto]) => (
              <option key={valor} value={valor}>
                {texto}
              </option>
            ))}
          </Selecao>
          <Campo
            label="Data e hora"
            type="datetime-local"
            value={quando}
            onChange={(e) => setQuando(e.target.value)}
          />
          {comPlacar && (
            <>
              <Campo
                label={`Gols ${p.casa.abreviacao}`}
                type="number"
                inputMode="numeric"
                min={0}
                max={99}
                required={status === 'ENCERRADA'}
                value={casa}
                onChange={(e) => setCasa(e.target.value)}
              />
              <Campo
                label={`Gols ${p.visitante.abreviacao}`}
                type="number"
                inputMode="numeric"
                min={0}
                max={99}
                required={status === 'ENCERRADA'}
                value={visitante}
                onChange={(e) => setVisitante(e.target.value)}
              />
            </>
          )}
        </div>
        <p className="text-sm text-text-muted">
          {p.resultadoManual
            ? 'Definido pelo administrador: a sincronização não altera esta partida.'
            : 'Ao salvar, a sincronização deixa de alterar esta partida até você devolvê-la ao automático.'}
        </p>
        <div className="flex flex-wrap gap-2">
          <button type="submit" className={BOTAO_PRIMARIO} disabled={pendente}>
            Salvar resultado
          </button>
          {p.resultadoManual && (
            <button
              type="button"
              className={BOTAO_SECUNDARIO}
              disabled={pendente}
              onClick={() => onSalvar(() => devolverResultado(p.id))}
            >
              Devolver ao automático
            </button>
          )}
        </div>
      </form>
    </Card>
  );
}

function CartaoScouts({
  partida: p,
  pendente,
  onSalvar,
}: {
  partida: PartidaAdmin;
  pendente: boolean;
  onSalvar: (linhas: LinhaScouts[], aoSalvar: () => void) => void;
}) {
  const regras = useQuery(regrasQuery);
  const [clubeId, setClubeId] = useState(p.casa.id);
  const [edicoes, setEdicoes] = useState<Record<number, Edicao>>({});

  const mudar = useCallback(
    (atletaId: number, { scouts, ...resto }: Partial<Edicao>) =>
      setEdicoes((atuais) => ({
        ...atuais,
        [atletaId]: {
          ...atuais[atletaId],
          ...resto,
          scouts: { ...atuais[atletaId]?.scouts, ...scouts },
        },
      })),
    [],
  );

  const linhas = p.atletas.flatMap((a) => {
    const edicao = edicoes[a.id];
    return (edicao && linhaAlterada(a, edicao)) ?? [];
  });

  return (
    <Card title="Scouts">
      <div className="flex flex-col gap-4">
        <div role="group" aria-label="Time" className="grid grid-cols-2 gap-2">
          {[p.casa, p.visitante].map((c) => (
            <button
              key={c.id}
              type="button"
              aria-pressed={c.id === clubeId}
              className={c.id === clubeId ? BOTAO_PRIMARIO : BOTAO_SECUNDARIO}
              onClick={() => setClubeId(c.id)}
            >
              <span className="truncate">{c.nome}</span>
            </button>
          ))}
        </div>
        {regras.data ? (
          <GradeScouts
            atletas={p.atletas.filter((a) => a.clubeId === clubeId && a.posicao !== 'TEC')}
            scouts={regras.data.scouts.filter((s) => s.posicoes.some((pos) => pos !== 'TEC'))}
            edicoes={edicoes}
            onMudar={mudar}
          />
        ) : (
          <EstadoConsulta erro={regras.error} onTentar={() => void regras.refetch()} />
        )}
        <p className="text-sm text-text-muted">
          O que você mudar vira manual (borda destacada) e a API não sobrescreve mais. O técnico
          pontua sozinho.
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            className={BOTAO_PRIMARIO}
            disabled={pendente || linhas.length === 0}
            onClick={() => onSalvar(linhas, () => setEdicoes({}))}
          >
            {linhas.length === 0
              ? 'Salvar scouts'
              : `Salvar scouts (${linhas.length} ${linhas.length === 1 ? 'atleta' : 'atletas'})`}
          </button>
          {linhas.length > 0 && (
            <button
              type="button"
              className={BOTAO_SECUNDARIO}
              disabled={pendente}
              onClick={() => setEdicoes({})}
            >
              Descartar
            </button>
          )}
        </div>
      </div>
    </Card>
  );
}

function CartaoApuracao({
  partida: p,
  pendente,
  onSalvar,
}: {
  partida: PartidaAdmin;
  pendente: boolean;
  onSalvar: (executar: Salvar) => void;
}) {
  const queryClient = useQueryClient();
  const [confirmando, setConfirmando] = useState(false);
  const reprocessar = useMutation({
    mutationFn: () => reprocessarPartida(p.id),
    onSettled: () => queryClient.invalidateQueries(),
  });
  const consolidada = p.statusRodada === 'CONSOLIDADA';

  return (
    <Card title="Apuração">
      <div className="flex flex-col gap-3">
        {p.naApi && (
          <p className="text-sm text-text-muted">
            {p.scoutsManuais
              ? 'A partida está pronta só com os scouts lançados aqui: a API não é consultada.'
              : 'A rodada espera os scouts da API. Se ela estiver fora do ar, lance os scouts e dê a partida como pronta.'}
          </p>
        )}
        <div className="flex flex-wrap gap-2">
          {p.naApi && (
            <button
              type="button"
              className={BOTAO_SECUNDARIO}
              disabled={pendente}
              onClick={() => onSalvar(() => marcarPronta(p.id, !p.scoutsManuais))}
            >
              {p.scoutsManuais ? 'Voltar a usar a API' : 'Dar como pronta'}
            </button>
          )}
          {(consolidada || p.statusRodada === 'EM_APURACAO') && (
            <button
              type="button"
              className={`${BOTAO_SECUNDARIO} text-danger`}
              disabled={reprocessar.isPending}
              onClick={() => setConfirmando(true)}
            >
              Reprocessar partida
            </button>
          )}
        </div>
        {reprocessar.isError && (
          <Aviso tipo="erro">
            {mensagemDeErro(reprocessar.error, 'Não foi possível reprocessar.')}
          </Aviso>
        )}
        {reprocessar.isSuccess && <ResultadoCiclo resumo={reprocessar.data} />}
      </div>
      {confirmando && (
        <DialogoConfirmacao
          titulo="Reprocessar a partida?"
          confirmar="Reprocessar partida"
          perigo
          onCancelar={() => setConfirmando(false)}
          onConfirmar={() => {
            setConfirmando(false);
            reprocessar.mutate();
          }}
        >
          <p>
            {consolidada
              ? `A rodada ${p.rodada} já foi consolidada: pontos, suspensões, patrimônio dos times e preços da rodada seguinte serão recalculados. Avise o grupo.`
              : 'Os scouts da partida são convertidos de novo e as parciais da rodada, recalculadas.'}
          </p>
        </DialogoConfirmacao>
      )}
    </Card>
  );
}
