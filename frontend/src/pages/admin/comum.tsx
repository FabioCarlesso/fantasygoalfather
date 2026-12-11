import { ArrowLeft } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { mensagemDeErro } from '../../api/client';
import type { Pagina, ResumoCiclo } from '../../api/admin';
import { Aviso, BOTAO_SECUNDARIO } from '../../components/Form';

/** Link de volta no topo das telas do painel. */
export function Voltar({
  para = '/admin',
  children = 'Administração',
}: {
  para?: string;
  children?: ReactNode;
}) {
  return (
    <Link
      to={para}
      className="mb-2 inline-flex min-h-touch items-center gap-1 text-sm font-semibold text-primary"
    >
      <ArrowLeft size={16} aria-hidden="true" />
      {children}
    </Link>
  );
}

/** Etiqueta pequena com borda (status, origem...). */
export function Etiqueta({ classe, children }: { classe?: string; children: ReactNode }) {
  return (
    <span
      className={`rounded-full border px-2 py-0.5 text-xs font-semibold ${classe ?? 'border-border text-text-muted'}`}
    >
      {children}
    </span>
  );
}

/** Carregando ou erro (com "Tentar de novo") de uma consulta. */
export function EstadoConsulta({ erro, onTentar }: { erro?: unknown; onTentar: () => void }) {
  if (!erro) {
    return (
      <p role="status" className="py-4 text-center text-sm text-text-muted">
        Carregando…
      </p>
    );
  }
  return (
    <div className="flex flex-col items-start gap-3">
      <Aviso tipo="erro">{mensagemDeErro(erro, 'Não foi possível carregar.')}</Aviso>
      <button type="button" className={BOTAO_SECUNDARIO} onClick={onTentar}>
        Tentar de novo
      </button>
    </div>
  );
}

/** O que a ação do ciclo fez e o que ainda falta. */
export function ResultadoCiclo({ resumo }: { resumo: ResumoCiclo }) {
  return (
    <div
      role="status"
      className={`rounded-lg border bg-surface p-4 text-sm text-text shadow-sm ${
        resumo.situacao === 'EXECUTADO' ? 'border-success' : 'border-warning'
      }`}
    >
      {resumo.situacao === 'IGNORADO' && (
        <p>O ciclo já estava rodando. Tente de novo em instantes.</p>
      )}
      {resumo.situacao === 'SEM_RODADA' && <p>A temporada ainda não tem rodadas.</p>}
      {resumo.situacao === 'EXECUTADO' && resumo.acoes.length === 0 && <p>Nada a fazer agora.</p>}
      <ul className="flex flex-col gap-1">
        {resumo.acoes.map((acao) => (
          <li key={acao}>{acao}</li>
        ))}
      </ul>
      {resumo.pendencias.length > 0 && (
        <p className="mt-2 text-warning">
          Ainda não dá para consolidar: {resumo.pendencias.length} partida(s) pendente(s).
        </p>
      )}
    </div>
  );
}

/** Anterior / próxima de uma lista paginada. */
export function Paginacao({
  page,
  onMudar,
}: {
  page: Pagina<unknown>['page'];
  onMudar: (pagina: number) => void;
}) {
  if (page.totalPages <= 1) return null;
  return (
    <nav aria-label="Páginas" className="flex items-center justify-between gap-2">
      <button
        type="button"
        className={BOTAO_SECUNDARIO}
        disabled={page.number === 0}
        onClick={() => onMudar(page.number - 1)}
      >
        Anterior
      </button>
      <span className="text-sm text-text-muted">
        {page.number + 1} de {page.totalPages}
      </span>
      <button
        type="button"
        className={BOTAO_SECUNDARIO}
        disabled={page.number + 1 >= page.totalPages}
        onClick={() => onMudar(page.number + 1)}
      >
        Próxima
      </button>
    </nav>
  );
}
