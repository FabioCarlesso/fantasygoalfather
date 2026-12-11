import { useQuery } from '@tanstack/react-query';
import { useSearchParams } from 'react-router';
import { auditoriaQuery, type RegistroAuditoria, type ResultadoAuditoria } from '../../api/admin';
import { Selecao } from '../../components/Form';
import { PageHeader } from '../../components/PageHeader';
import { EstadoConsulta, Etiqueta, Paginacao, Voltar } from './comum';
import { dataHora } from './textos';

const RESULTADOS: Record<ResultadoAuditoria, { texto: string; classe: string }> = {
  SUCESSO: { texto: 'Sucesso', classe: 'border-success text-success' },
  FALHA: { texto: 'Falha', classe: 'border-danger text-danger' },
  NEGADO: { texto: 'Negado', classe: 'border-warning text-warning' },
};

/** Nome das ações; rota nova sem nome aqui aparece como veio. */
const ACOES: Record<string, string> = {
  'POST /api/admin/rodadas/ciclo/avancar': 'Rodou o ciclo',
  'POST /api/admin/rodadas/{numero}/status': 'Mudou o status da rodada',
  'POST /api/admin/rodadas/{numero}/apuracao': 'Apurou a rodada',
  'POST /api/admin/rodadas/{numero}/reprocessamento': 'Reprocessou a rodada',
  'PUT /api/admin/partidas/{id}/resultado': 'Definiu o resultado da partida',
  'DELETE /api/admin/partidas/{id}/resultado': 'Devolveu o resultado ao automático',
  'PUT /api/admin/partidas/{id}/scouts': 'Lançou scouts da partida',
  'PUT /api/admin/partidas/{id}/pronta': 'Deu a partida como pronta',
  'DELETE /api/admin/partidas/{id}/pronta': 'Voltou a usar a API na partida',
  'POST /api/admin/partidas/{id}/reprocessamento': 'Reprocessou a partida',
  'POST /api/admin/scouts/partidas/{partidaId}/ingestao': 'Buscou os scouts da partida',
  'POST /api/admin/scouts/rodadas/{rodada}/ingestao': 'Buscou os scouts da rodada',
  'POST /api/admin/scouts/rodadas/{rodada}/reprocessamento': 'Reconverteu os scouts da rodada',
  'PUT /api/admin/scouts/partidas/{partidaId}/atletas/{atletaId}': 'Corrigiu scouts de um atleta',
  'PUT /api/admin/mercado/atletas/{id}/status': 'Mudou o status de um atleta',
  'DELETE /api/admin/mercado/atletas/{id}/status': 'Devolveu um atleta ao automático',
  'POST /api/admin/mercado/contundidos': 'Atualizou os contundidos',
  'POST /api/admin/mercado/precos-iniciais': 'Definiu os preços iniciais',
  'PUT /api/admin/mercado/faixas-preco-inicial/{posicao}': 'Mudou a faixa de preço inicial',
  'POST /api/admin/usuarios': 'Cadastrou um participante',
  'PUT /api/admin/usuarios/{id}': 'Editou um participante',
  'POST /api/admin/usuarios/{id}/desativar': 'Desativou um participante',
  'POST /api/admin/usuarios/{id}/reativar': 'Reativou um participante',
  'POST /api/admin/usuarios/{id}/link': 'Gerou um link de acesso',
  'PUT /api/admin/regras/config': 'Mudou as regras do jogo',
  'PUT /api/admin/regras/scouts/{codigo}': 'Mudou o peso de um scout',
  'POST /api/admin/sincronizacao': 'Iniciou a sincronização',
};

function Registro({ registro: r }: { registro: RegistroAuditoria }) {
  const resultado = RESULTADOS[r.resultado];
  return (
    <li className="flex flex-col gap-1 rounded-lg border border-border bg-surface p-3 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <span className="font-semibold break-words text-text">{ACOES[r.acao] ?? r.acao}</span>
        <Etiqueta classe={resultado.classe}>
          {resultado.texto} ({r.statusHttp})
        </Etiqueta>
      </div>
      <span className="text-xs text-text-muted">
        {r.usuario} · {dataHora(r.quando)}
      </span>
      {r.detalhe && <span className="text-sm break-words text-text">{r.detalhe}</span>}
      <span className="text-xs break-all text-text-muted">{r.caminho}</span>
    </li>
  );
}

/** Log de auditoria (ADMIN), do mais novo para o mais antigo. */
export function AuditoriaAdminPage() {
  const [url, setUrl] = useSearchParams();
  const resultado = url.get('resultado') ?? '';
  const pagina = Number(url.get('pagina')) || 0;
  const registros = useQuery(auditoriaQuery(pagina, resultado));

  return (
    <>
      <Voltar />
      <PageHeader title="Auditoria">Tudo o que foi feito no painel, e por quem.</PageHeader>
      <div className="flex max-w-3xl flex-col gap-4">
        <Selecao
          label="Resultado"
          value={resultado}
          onChange={(e) =>
            setUrl(e.target.value ? { resultado: e.target.value } : {}, { replace: true })
          }
        >
          <option value="">Todos</option>
          <option value="SUCESSO">Sucesso</option>
          <option value="FALHA">Falha</option>
          <option value="NEGADO">Negado</option>
        </Selecao>
        {!registros.data ? (
          <EstadoConsulta erro={registros.error} onTentar={() => void registros.refetch()} />
        ) : registros.data.content.length === 0 ? (
          <p className="text-sm text-text-muted">Nenhuma ação registrada.</p>
        ) : (
          <>
            <ul className="flex flex-col gap-2" aria-label="Ações">
              {registros.data.content.map((r) => (
                <Registro key={r.id} registro={r} />
              ))}
            </ul>
            <Paginacao
              page={registros.data.page}
              onMudar={(p) =>
                setUrl({ ...(resultado ? { resultado } : {}), ...(p ? { pagina: String(p) } : {}) })
              }
            />
          </>
        )}
      </div>
    </>
  );
}
