import { useQuery } from '@tanstack/react-query';
import { saudeQuery, type ExecucaoJob, type PainelSaude } from '../../api/admin';
import { Card } from '../../components/Card';
import { PageHeader } from '../../components/PageHeader';
import { EstadoConsulta, Etiqueta, Voltar } from './comum';
import { dataHora } from './textos';

const STATUS: Record<ExecucaoJob['status'], { texto: string; classe: string }> = {
  EXECUTANDO: { texto: 'Executando', classe: 'border-info text-info' },
  SUCESSO: { texto: 'Sucesso', classe: 'border-success text-success' },
  FALHA: { texto: 'Falha', classe: 'border-danger text-danger' },
};

const JOBS: Record<string, string> = {
  'sync-api-football': 'Sincronização diária',
  'contundidos-api-football': 'Contundidos',
  'ciclo-fechamento': 'Fechamento do mercado',
  'ciclo-apuracao': 'Apuração da rodada',
  'backfill-scouts': 'Scouts das rodadas antigas',
};

const nomeDoJob = (job: string) => JOBS[job] ?? job;

function Execucao({ execucao: e }: { execucao: ExecucaoJob }) {
  const status = STATUS[e.status];
  return (
    <li className="flex flex-col gap-1 border-t border-border py-2 first:border-t-0">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="text-sm font-semibold text-text">
          {nomeDoJob(e.job)}
          {e.rodada != null && ` · rodada ${e.rodada}`}
        </span>
        <Etiqueta classe={status.classe}>{status.texto}</Etiqueta>
      </div>
      <span className="text-xs text-text-muted">
        {dataHora(e.inicio)}
        {e.duracaoMs != null && ` · ${(e.duracaoMs / 1000).toLocaleString('pt-BR')} s`}
      </span>
      {e.erro && <span className="text-xs break-words text-danger">{e.erro}</span>}
    </li>
  );
}

function Cota({ cota }: { cota: NonNullable<PainelSaude['cota']> }) {
  const cor = cota.percentual >= cota.percentualAlerta ? 'bg-danger' : 'bg-primary';
  return (
    <>
      <p className="text-sm text-text">
        {cota.consumoHoje} de {cota.limiteDiario} requisições hoje ({cota.percentual}%)
      </p>
      <div
        role="progressbar"
        aria-label="Cota usada"
        aria-valuenow={cota.percentual}
        aria-valuemin={0}
        aria-valuemax={100}
        className="mt-2 h-3 overflow-hidden rounded-full bg-surface-2"
      >
        <div
          className={`h-full ${cor}`}
          style={{ width: `${Math.min(100, Math.max(0, cota.percentual))}%` }}
        />
      </div>
    </>
  );
}

/** Painel de saúde (ADMIN): jobs, cota da API-Football e erros. */
export function SaudeAdminPage() {
  const saude = useQuery(saudeQuery);

  return (
    <>
      <Voltar />
      <PageHeader title="Saúde do sistema" />
      {saude.data ? (
        <Painel painel={saude.data} />
      ) : (
        <EstadoConsulta erro={saude.error} onTentar={() => void saude.refetch()} />
      )}
    </>
  );
}

function Painel({ painel }: { painel: PainelSaude }) {
  const canais = [painel.alertas.discord && 'Discord', painel.alertas.telegram && 'Telegram']
    .filter(Boolean)
    .join(' e ');
  return (
    <div className="grid gap-4 min-[900px]:grid-cols-2">
      <Card title="Cota da API-Football">
        {painel.cota ? (
          <Cota cota={painel.cota} />
        ) : (
          <p className="text-sm text-text-muted">Sem informação da cota.</p>
        )}
      </Card>

      <Card title="Alertas">
        <p className="text-sm text-text">
          {canais
            ? `Enviados para ${canais}.`
            : 'Nenhum canal configurado: os alertas ficam só no log.'}
        </p>
        {painel.alertasRecentes.length > 0 && (
          <ul className="mt-2 flex flex-col gap-1">
            {painel.alertasRecentes.map((a) => (
              <li key={a.chave} className="text-xs break-all text-text-muted">
                {dataHora(a.enviadoEm)} · {a.chave}
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card title="Jobs">
        {painel.jobs.length === 0 && (
          <p className="text-sm text-text-muted">Nenhum job rodou ainda.</p>
        )}
        <ul aria-label="Jobs">
          {painel.jobs.map((j) => (
            <li
              key={j.job}
              className="flex flex-wrap items-center justify-between gap-2 border-t border-border py-2 first:border-t-0"
            >
              <span className="flex min-w-0 flex-col">
                <span className="text-sm font-semibold text-text">{nomeDoJob(j.job)}</span>
                <span className="text-xs text-text-muted">
                  {j.ultimaExecucao ? dataHora(j.ultimaExecucao.inicio) : 'ainda não rodou'}
                </span>
              </span>
              <span className="flex gap-1">
                {j.atrasado && <Etiqueta classe="border-warning text-warning">Atrasado</Etiqueta>}
                {j.ultimaExecucao && (
                  <Etiqueta classe={STATUS[j.ultimaExecucao.status].classe}>
                    {STATUS[j.ultimaExecucao.status].texto}
                  </Etiqueta>
                )}
              </span>
            </li>
          ))}
        </ul>
      </Card>

      <Card title="Erros">
        {painel.falhasRecentes.length === 0 ? (
          <p className="text-sm text-text-muted">Nenhuma falha registrada.</p>
        ) : (
          <ul aria-label="Erros">
            {painel.falhasRecentes.map((e) => (
              <Execucao key={e.id} execucao={e} />
            ))}
          </ul>
        )}
      </Card>

      <Card title="Últimas execuções" className="min-[900px]:col-span-2">
        {painel.ultimasExecucoes.length === 0 ? (
          <p className="text-sm text-text-muted">Nenhuma execução registrada.</p>
        ) : (
          <ul aria-label="Últimas execuções">
            {painel.ultimasExecucoes.map((e) => (
              <Execucao key={e.id} execucao={e} />
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}
