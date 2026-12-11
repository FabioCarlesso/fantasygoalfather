import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router';
import {
  apurarRodada,
  avancarCiclo,
  cicloAdminQuery,
  mudarStatusRodada,
  reprocessarRodada,
  type CicloAdmin,
  type PartidaCiclo,
  type ResumoCiclo,
} from '../../api/admin';
import { mensagemDeErro } from '../../api/client';
import { Card } from '../../components/Card';
import { DialogoConfirmacao } from '../../components/DialogoConfirmacao';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo } from '../../components/Form';
import { PageHeader } from '../../components/PageHeader';
import { EstadoConsulta, Etiqueta, ResultadoCiclo, Voltar } from './comum';
import { dataHora, deCampoData, SITUACAO_PARTIDA, STATUS_PARTIDA, STATUS_RODADA } from './textos';

interface Acao {
  rotulo: string;
  titulo: string;
  texto: ReactNode;
  perigo?: boolean;
  /** Pede o novo horário de fechamento. */
  comHorario?: boolean;
  /** Ação principal da tela. */
  principal?: boolean;
  executar: (horario?: string) => Promise<ResumoCiclo>;
}

/** Ações possíveis no estado atual da rodada. */
function acoesDe(ciclo: CicloAdmin): Acao[] {
  const { rodada, status } = ciclo;
  const acoes: Acao[] = [];
  const pode = (destino: CicloAdmin['status']) => ciclo.transicoesPermitidas.includes(destino);
  if (pode('FECHADO')) {
    acoes.push({
      rotulo: 'Fechar mercado',
      titulo: `Fechar o mercado da rodada ${rodada}?`,
      texto: <p>Ninguém mais consegue mudar a escalação desta rodada.</p>,
      principal: true,
      executar: () => mudarStatusRodada(rodada, 'FECHADO'),
    });
  }
  if (pode('EM_APURACAO')) {
    acoes.push({
      rotulo: 'Iniciar apuração',
      titulo: `Iniciar a apuração da rodada ${rodada}?`,
      texto: <p>Depois disso, o mercado desta rodada não pode mais ser reaberto.</p>,
      principal: true,
      executar: () => mudarStatusRodada(rodada, 'EM_APURACAO'),
    });
  }
  if (pode('ABERTO')) {
    acoes.push({
      rotulo: 'Reabrir mercado',
      titulo: `Reabrir o mercado da rodada ${rodada}?`,
      texto: <p>Todos voltam a poder mudar a escalação, que já estava visível para os outros.</p>,
      perigo: true,
      comHorario: true,
      executar: (horario) => mudarStatusRodada(rodada, 'ABERTO', horario),
    });
  }
  if (status === 'EM_APURACAO' && ciclo.atual) {
    acoes.push({
      rotulo: 'Apurar agora',
      titulo: '',
      texto: null,
      principal: true,
      executar: () => apurarRodada(rodada),
    });
  }
  if (ciclo.podeReprocessar) {
    acoes.push({
      rotulo: 'Reprocessar rodada',
      titulo: `Reprocessar a rodada ${rodada}?`,
      perigo: true,
      texto:
        status === 'CONSOLIDADA' ? (
          <p>
            Os pontos, as suspensões, o patrimônio dos times e os preços da rodada {rodada + 1}{' '}
            serão recalculados. Avise o grupo: quem já escalou pode ver o saldo mudar.
          </p>
        ) : (
          <p>Os scouts são convertidos de novo e as parciais, recalculadas.</p>
        ),
      executar: () => reprocessarRodada(rodada),
    });
  }
  if (pode('CONSOLIDADA')) {
    acoes.push({
      rotulo: 'Consolidar rodada',
      titulo: `Consolidar a rodada ${rodada}?`,
      perigo: true,
      texto: (
        <>
          <p>
            Os pontos viram finais, os preços mudam e o mercado da rodada seguinte abre. Não dá para
            voltar.
          </p>
          {ciclo.pendencias.length > 0 && (
            <div className="rounded-md border border-warning p-3">
              <p className="font-semibold text-warning">
                Partidas pendentes: sem scouts, os atletas delas ficam com 0.
              </p>
              <ul className="mt-1 list-disc pl-5">
                {ciclo.pendencias.map((p) => (
                  <li key={p}>{p}</li>
                ))}
              </ul>
            </div>
          )}
        </>
      ),
      executar: () => mudarStatusRodada(rodada, 'CONSOLIDADA'),
    });
  }
  if (ciclo.atual && status !== 'CONSOLIDADA') {
    acoes.push({
      rotulo: 'Rodar o ciclo',
      titulo: 'Rodar o ciclo automático agora?',
      texto: (
        <p>
          Faz o que o job faria: fecha o mercado se já passou da hora, apura e, se tudo estiver
          pronto, consolida e abre a rodada seguinte.
        </p>
      ),
      executar: () => avancarCiclo(),
    });
  }
  return acoes;
}

function LinhaPartida({ partida: p }: { partida: PartidaCiclo }) {
  const situacao = SITUACAO_PARTIDA[p.situacao];
  const placar =
    p.placarCasa != null && p.placarVisitante != null
      ? `${p.casa} ${p.placarCasa} x ${p.placarVisitante} ${p.visitante}`
      : `${p.casa} x ${p.visitante}`;
  return (
    <li>
      <Link
        to={`/admin/partidas/${p.id}`}
        className="flex min-h-touch items-center gap-3 rounded-lg border border-border bg-surface p-3 shadow-sm transition-shadow hover:shadow-md"
      >
        <span className="flex min-w-0 flex-1 flex-col gap-1">
          <span className="font-semibold text-text">{placar}</span>
          <span className="text-xs text-text-muted">
            {dataHora(p.dataHora)} · {STATUS_PARTIDA[p.status]} · {p.atletasComScouts} atletas com
            scouts
          </span>
          <span className="flex flex-wrap gap-1">
            <Etiqueta classe={situacao.classe}>{situacao.texto}</Etiqueta>
            {p.resultadoManual && <Etiqueta>Resultado manual</Etiqueta>}
            {p.scoutsManuais && <Etiqueta>Scouts manuais</Etiqueta>}
          </span>
        </span>
        <ChevronRight size={20} aria-hidden="true" className="shrink-0 text-text-muted" />
      </Link>
    </li>
  );
}

/** Controle da rodada (ADMIN): mercado, apuração, consolidação e as partidas. `?rodada=N`: outra rodada. */
export function RodadaAdminPage() {
  const [busca] = useSearchParams();
  const ciclo = useQuery(cicloAdminQuery(busca.get('rodada') ?? undefined));

  return (
    <>
      <Voltar />
      {ciclo.data ? (
        <Rodada key={busca.get('rodada') ?? 'atual'} ciclo={ciclo.data} />
      ) : (
        <>
          <PageHeader title="Rodada" />
          <EstadoConsulta erro={ciclo.error} onTentar={() => void ciclo.refetch()} />
          {ciclo.isError && busca.has('rodada') && (
            <Link to="/admin/rodada" className="mt-3 inline-block font-semibold text-primary">
              Ir para a rodada atual
            </Link>
          )}
        </>
      )}
    </>
  );
}

function Rodada({ ciclo }: { ciclo: CicloAdmin }) {
  const queryClient = useQueryClient();
  const [confirmando, setConfirmando] = useState<Acao | null>(null);
  const [horario, setHorario] = useState('');
  const acao = useMutation({
    mutationFn: ({ acao: a, horario: h }: { acao: Acao; horario?: string }) => a.executar(h),
    // Mexe em rodada, mercado, times e pontos: tudo o que estiver em cache pode ter mudado.
    onSettled: () => queryClient.invalidateQueries(),
  });

  function executar(a: Acao) {
    setConfirmando(null);
    acao.mutate({ acao: a, horario: a.comHorario ? deCampoData(horario) : undefined });
  }

  const passo =
    'flex size-11 items-center justify-center rounded-md border border-border bg-surface text-text';
  return (
    <>
      <PageHeader title={`Rodada ${ciclo.rodada}`}>
        {ciclo.atual ? 'Rodada atual' : 'Outra rodada'} da temporada {ciclo.temporada}.
      </PageHeader>
      <div className="flex max-w-3xl flex-col gap-4">
        <nav aria-label="Rodadas" className="flex items-center gap-2">
          {ciclo.rodada > 1 && (
            <Link to={`?rodada=${ciclo.rodada - 1}`} className={passo} aria-label="Rodada anterior">
              <ChevronLeft size={20} aria-hidden="true" />
            </Link>
          )}
          <Link to={`?rodada=${ciclo.rodada + 1}`} className={passo} aria-label="Próxima rodada">
            <ChevronRight size={20} aria-hidden="true" />
          </Link>
          {!ciclo.atual && (
            <Link to="/admin/rodada" className="px-2 text-sm font-semibold text-primary">
              Rodada atual
            </Link>
          )}
        </nav>

        <Card title={STATUS_RODADA[ciclo.status]}>
          <dl className="grid grid-cols-2 gap-3 text-sm">
            <div>
              <dt className="text-text-muted">Fechamento do mercado</dt>
              <dd className="text-text">
                {dataHora(ciclo.fechamentoMercado)}
                {ciclo.fechamentoCalculado && ' (previsto)'}
              </dd>
            </div>
            <div>
              <dt className="text-text-muted">Última apuração</dt>
              <dd className="text-text">{dataHora(ciclo.marcos.ultimaApuracaoEm)}</dd>
            </div>
            <div>
              <dt className="text-text-muted">Partidas prontas</dt>
              <dd className="text-text">
                {ciclo.partidas.prontas} de {ciclo.partidas.total - ciclo.partidas.foraDaJanela}
              </dd>
            </div>
            <div>
              <dt className="text-text-muted">Atletas com pontos</dt>
              <dd className="text-text">{ciclo.pontuacoes}</dd>
            </div>
          </dl>
          <div className="mt-4 flex flex-wrap gap-2">
            {acoesDe(ciclo).map((a) => (
              <button
                key={a.rotulo}
                type="button"
                disabled={acao.isPending}
                className={
                  a.principal
                    ? BOTAO_PRIMARIO
                    : `${BOTAO_SECUNDARIO} ${a.perigo ? 'text-danger' : ''}`
                }
                onClick={() => (a.titulo ? setConfirmando(a) : executar(a))}
              >
                {a.rotulo}
              </button>
            ))}
          </div>
        </Card>

        {acao.isPending && (
          <p role="status" className="text-sm text-text-muted">
            Executando…
          </p>
        )}
        {acao.isError && (
          <Aviso tipo="erro">{mensagemDeErro(acao.error, 'A ação não foi concluída.')}</Aviso>
        )}
        {acao.isSuccess && <ResultadoCiclo resumo={acao.data} />}

        <h2 className="text-lg font-semibold text-text">Partidas</h2>
        {ciclo.detalhes.length === 0 ? (
          <p className="text-sm text-text-muted">A rodada ainda não tem partidas.</p>
        ) : (
          <ul className="flex flex-col gap-2" aria-label="Partidas">
            {ciclo.detalhes.map((p) => (
              <LinhaPartida key={p.id} partida={p} />
            ))}
          </ul>
        )}
      </div>

      {confirmando && (
        <DialogoConfirmacao
          titulo={confirmando.titulo}
          confirmar={confirmando.rotulo}
          perigo={confirmando.perigo}
          onConfirmar={() => executar(confirmando)}
          onCancelar={() => setConfirmando(null)}
        >
          {confirmando.texto}
          {confirmando.comHorario && (
            <Campo
              label="Novo fechamento"
              type="datetime-local"
              value={horario}
              onChange={(e) => setHorario(e.target.value)}
              dica="Vazio: pouco antes do primeiro jogo, se ele ainda não começou."
            />
          )}
        </DialogoConfirmacao>
      )}
    </>
  );
}
