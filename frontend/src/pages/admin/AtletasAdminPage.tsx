import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import {
  ADMIN_KEY,
  atletasStatusQuery,
  atualizarContundidos,
  clubesQuery,
  definirStatusAtleta,
  devolverStatusAtleta,
  type AtletaStatus,
} from '../../api/admin';
import { mensagemDeErro } from '../../api/client';
import type { StatusAtleta } from '../../api/mercado';
import { POSICOES } from '../../api/regras';
import { AvatarIniciais } from '../../components/AvatarIniciais';
import { Card } from '../../components/Card';
import { Aviso, BOTAO_SECUNDARIO, Campo, Selecao } from '../../components/Form';
import { PageHeader } from '../../components/PageHeader';
import { StatusBadge } from '../../components/StatusBadge';
import { EstadoConsulta, Etiqueta, Paginacao, Voltar } from './comum';

const STATUS: [StatusAtleta, string][] = [
  ['PROVAVEL', 'Provável'],
  ['DUVIDA', 'Dúvida'],
  ['SUSPENSO', 'Suspenso'],
  ['CONTUNDIDO', 'Contundido'],
  ['NULO', 'Nulo'],
];

/** Status dos atletas (ADMIN): lista com filtros (na URL) e correção manual. */
export function AtletasAdminPage() {
  const queryClient = useQueryClient();
  const [url, setUrl] = useSearchParams();
  const filtro = (nome: string) => url.get(nome) ?? '';
  const filtros = {
    clube: filtro('clube'),
    posicao: filtro('posicao'),
    status: filtro('status'),
    origem: filtro('origem'),
    busca: filtro('busca'),
    pagina: Number(filtro('pagina')) || 0,
  };
  const [busca, setBusca] = useState(filtros.busca);
  const clubes = useQuery(clubesQuery);
  const atletas = useQuery(atletasStatusQuery(filtros));

  function filtrar(nome: string, valor: string) {
    setUrl(
      (atual) => {
        const novo = new URLSearchParams(atual);
        if (nome !== 'pagina') novo.delete('pagina');
        if (valor) novo.set(nome, valor);
        else novo.delete(nome);
        return novo;
      },
      { replace: true, preventScrollReset: nome !== 'pagina' },
    );
  }

  const atualizarLista = () => {
    void queryClient.invalidateQueries({ queryKey: [...ADMIN_KEY, 'atletas'] });
    void queryClient.invalidateQueries({ queryKey: ['mercado'] });
  };
  const mudar = useMutation({
    mutationFn: ({ id, status }: { id: number; status: StatusAtleta | null }) =>
      status ? definirStatusAtleta(id, status) : devolverStatusAtleta(id),
    onSuccess: atualizarLista,
  });
  const contundidos = useMutation({ mutationFn: atualizarContundidos, onSuccess: atualizarLista });

  return (
    <>
      <Voltar />
      <PageHeader title="Status dos atletas">
        A correção manual vale até a abertura da próxima rodada; depois o atleta volta ao
        automático.
      </PageHeader>
      <div className="flex max-w-3xl flex-col gap-4">
        <Card aria-label="Filtros">
          <div className="grid grid-cols-2 gap-3">
            <Selecao
              label="Clube"
              value={filtros.clube}
              onChange={(e) => filtrar('clube', e.target.value)}
            >
              <option value="">Todos</option>
              {clubes.data?.content.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.nome}
                </option>
              ))}
            </Selecao>
            <Selecao
              label="Posição"
              value={filtros.posicao}
              onChange={(e) => filtrar('posicao', e.target.value)}
            >
              <option value="">Todas</option>
              {POSICOES.map((p) => (
                <option key={p}>{p}</option>
              ))}
            </Selecao>
            <Selecao
              label="Status"
              value={filtros.status}
              onChange={(e) => filtrar('status', e.target.value)}
            >
              <option value="">Todos</option>
              {STATUS.map(([valor, texto]) => (
                <option key={valor} value={valor}>
                  {texto}
                </option>
              ))}
            </Selecao>
            <Selecao
              label="Origem"
              value={filtros.origem}
              onChange={(e) => filtrar('origem', e.target.value)}
            >
              <option value="">Todas</option>
              <option value="AUTOMATICO">Automático</option>
              <option value="MANUAL">Manual</option>
            </Selecao>
          </div>
          <form
            className="mt-3 flex items-end gap-2"
            onSubmit={(e: FormEvent) => {
              e.preventDefault();
              filtrar('busca', busca.trim());
            }}
          >
            <div className="min-w-0 flex-1">
              <Campo
                label="Nome"
                type="search"
                value={busca}
                onChange={(e) => setBusca(e.target.value)}
              />
            </div>
            <button type="submit" className={BOTAO_SECUNDARIO}>
              Buscar
            </button>
          </form>
        </Card>

        <div className="flex flex-col items-start gap-2">
          <button
            type="button"
            className={BOTAO_SECUNDARIO}
            disabled={contundidos.isPending}
            onClick={() => contundidos.mutate()}
          >
            {contundidos.isPending ? 'Atualizando…' : 'Atualizar contundidos pela API'}
          </button>
          {contundidos.isSuccess && (
            <Aviso tipo="sucesso">
              {contundidos.data.situacao === 'ADIADA'
                ? 'Sem cota da API-Football agora: nada mudou.'
                : `${contundidos.data.contundidos} contundidos e ${contundidos.data.recuperados} recuperados.`}
            </Aviso>
          )}
        </div>
        {(mudar.isError || contundidos.isError) && (
          <Aviso tipo="erro">
            {mensagemDeErro(mudar.error ?? contundidos.error, 'Não foi possível salvar.')}
          </Aviso>
        )}

        {!atletas.data ? (
          <EstadoConsulta erro={atletas.error} onTentar={() => void atletas.refetch()} />
        ) : atletas.data.content.length === 0 ? (
          <p className="text-sm text-text-muted">Nenhum atleta com esses filtros.</p>
        ) : (
          <>
            <p className="text-sm text-text-muted">{atletas.data.page.totalElements} atletas</p>
            <ul className="flex flex-col gap-2" aria-label="Atletas">
              {atletas.data.content.map((a) => (
                <LinhaAtleta
                  key={a.id}
                  atleta={a}
                  pendente={mudar.isPending}
                  onMudar={(status) => mudar.mutate({ id: a.id, status })}
                />
              ))}
            </ul>
            <Paginacao
              page={atletas.data.page}
              onMudar={(p) => filtrar('pagina', p ? String(p) : '')}
            />
          </>
        )}
      </div>
    </>
  );
}

function LinhaAtleta({
  atleta: a,
  pendente,
  onMudar,
}: {
  atleta: AtletaStatus;
  pendente: boolean;
  /** Nulo: volta ao automático. */
  onMudar: (status: StatusAtleta | null) => void;
}) {
  const manual = a.statusOrigem === 'MANUAL';
  return (
    <li
      aria-label={a.apelido}
      className="flex flex-wrap items-center gap-3 rounded-lg border border-border bg-surface p-3 shadow-sm"
    >
      <AvatarIniciais nome={a.apelido} />
      <div className="flex min-w-0 flex-1 flex-col gap-1">
        <span className="truncate font-semibold text-text">{a.apelido}</span>
        <span className="text-xs text-text-muted">
          {a.posicao} · {a.clube?.nome ?? 'Sem clube'}
        </span>
        <span className="flex flex-wrap items-center gap-2">
          <StatusBadge status={a.status} />
          <Etiqueta classe={manual ? 'border-accent text-text' : undefined}>
            {manual ? 'Manual' : 'Automático'}
          </Etiqueta>
        </span>
      </div>
      <div className="flex w-full items-center gap-2 sm:w-auto">
        <select
          aria-label={`Mudar status de ${a.apelido}`}
          className="min-h-touch min-w-0 flex-1 rounded-md border border-border bg-surface px-3 text-text"
          value={a.status}
          disabled={pendente}
          onChange={(e) => onMudar(e.target.value as StatusAtleta)}
        >
          {STATUS.map(([valor, texto]) => (
            <option key={valor} value={valor}>
              {texto}
            </option>
          ))}
        </select>
        {manual ? (
          <button
            type="button"
            className={BOTAO_SECUNDARIO}
            disabled={pendente}
            onClick={() => onMudar(null)}
          >
            Automático
          </button>
        ) : (
          <button
            type="button"
            className={BOTAO_SECUNDARIO}
            disabled={pendente}
            onClick={() => onMudar(a.status)}
          >
            Fixar
          </button>
        )}
      </div>
    </li>
  );
}
