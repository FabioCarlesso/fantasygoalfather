import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Copy, MessageCircle } from 'lucide-react';
import { useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { mensagemDeErro } from '../api/client';
import {
  adicionarMembro,
  criarLiga,
  editarLiga,
  gerarConvite,
  LIGAS_KEY,
  ligasAdminQuery,
  membrosQuery,
  removerMembro,
  revogarConvite,
  type CriterioDesempate,
  type DadosLiga,
  type LigaAdmin,
} from '../api/ligas';
import { listarUsuarios } from '../api/usuarios';
import { EstadoSessao } from '../auth/RequireAuth';
import { Card } from '../components/Card';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo, Selecao } from '../components/Form';
import { PageHeader } from '../components/PageHeader';

/** Ordens de desempate que o ADMIN pode escolher (docs/REGRAS.md §6). */
const DESEMPATES: { criterios: CriterioDesempate[]; texto: string }[] = [
  {
    criterios: ['MAIOR_PONTUACAO', 'PATRIMONIO'],
    texto: 'Maior pontuação em uma rodada, depois patrimônio',
  },
  {
    criterios: ['PATRIMONIO', 'MAIOR_PONTUACAO'],
    texto: 'Patrimônio, depois maior pontuação em uma rodada',
  },
  { criterios: ['MAIOR_PONTUACAO'], texto: 'Só a maior pontuação em uma rodada' },
  { criterios: ['PATRIMONIO'], texto: 'Só o patrimônio' },
];

const PADRAO: CriterioDesempate[] = ['MAIOR_PONTUACAO', 'PATRIMONIO'];

function FormLiga({
  inicial,
  rotulo,
  pendente,
  onSalvar,
}: {
  inicial: DadosLiga;
  rotulo: string;
  pendente: boolean;
  onSalvar: (dados: DadosLiga) => void;
}) {
  const [nome, setNome] = useState(inicial.nome);
  const [desempate, setDesempate] = useState(inicial.desempate.join(','));

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    onSalvar({ nome: nome.trim(), desempate: desempate.split(',') as CriterioDesempate[] });
  }

  return (
    <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
      <Campo
        label="Nome da liga"
        maxLength={60}
        required
        value={nome}
        onChange={(e) => setNome(e.target.value)}
      />
      <Selecao label="Desempate" value={desempate} onChange={(e) => setDesempate(e.target.value)}>
        {DESEMPATES.map((d) => (
          <option key={d.texto} value={d.criterios.join(',')}>
            {d.texto}
          </option>
        ))}
      </Selecao>
      <button
        type="submit"
        className={BOTAO_PRIMARIO}
        disabled={pendente || !nome.trim() || !desempate}
      >
        {pendente ? 'Salvando…' : rotulo}
      </button>
    </form>
  );
}

/** Link de convite recém-gerado, para copiar ou mandar no grupo. */
function LinkConvite({ nome, url }: { nome: string; url: string }) {
  const campo = useRef<HTMLInputElement>(null);
  const [copiado, setCopiado] = useState(false);

  async function copiar() {
    try {
      await navigator.clipboard.writeText(url);
      setCopiado(true);
    } catch {
      // Sem acesso à área de transferência: deixa selecionado para copiar à mão.
      campo.current?.select();
    }
  }

  return (
    <div className="flex flex-col gap-3 rounded-md border border-primary p-3">
      <p className="text-sm text-text-muted">
        Mande este link no grupo: serve para todos, até você revogar ou gerar outro. Ele não aparece
        de novo depois que você sair desta tela.
      </p>
      <input
        ref={campo}
        aria-label="Link de convite"
        readOnly
        value={url}
        onFocus={(e) => e.target.select()}
        className="min-h-touch w-full rounded-md border border-border bg-surface-2 px-3 font-mono text-xs text-text"
      />
      <div className="flex flex-wrap gap-2">
        <button type="button" onClick={() => void copiar()} className={BOTAO_SECUNDARIO}>
          <Copy size={18} aria-hidden="true" />
          {copiado ? 'Copiado!' : 'Copiar link'}
        </button>
        <a
          href={`https://wa.me/?text=${encodeURIComponent(`Entre na liga ${nome} do Goalfather: ${url}`)}`}
          target="_blank"
          rel="noreferrer"
          className={BOTAO_PRIMARIO}
        >
          <MessageCircle size={18} aria-hidden="true" />
          Enviar no WhatsApp
        </a>
      </div>
    </div>
  );
}

function ConviteDaLiga({ liga }: { liga: LigaAdmin }) {
  const queryClient = useQueryClient();
  const [url, setUrl] = useState<string | null>(null);
  const atualizar = () => queryClient.invalidateQueries({ queryKey: ligasAdminQuery.queryKey });
  const gerar = useMutation({
    mutationFn: () => gerarConvite(liga.id),
    onSuccess: (convite) => {
      setUrl(convite.url);
      void atualizar();
    },
  });
  const revogar = useMutation({
    mutationFn: () => revogarConvite(liga.id),
    onSuccess: () => {
      setUrl(null);
      void atualizar();
    },
  });
  const pendente = gerar.isPending || revogar.isPending;

  return (
    <Card title="Link de convite">
      <div className="flex flex-col gap-3">
        <p className="text-sm text-text-muted">
          {liga.conviteAtivo
            ? 'Há um link ativo. Gerar outro invalida o anterior.'
            : 'Nenhum link ativo: só você pode incluir participantes.'}
        </p>
        {(gerar.isError || revogar.isError) && (
          <Aviso tipo="erro">Não foi possível atualizar o convite. Tente de novo.</Aviso>
        )}
        {url && <LinkConvite nome={liga.nome} url={url} />}
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            className={BOTAO_SECUNDARIO}
            disabled={pendente}
            onClick={() => gerar.mutate()}
          >
            {liga.conviteAtivo ? 'Gerar novo link' : 'Gerar link'}
          </button>
          {liga.conviteAtivo && (
            <button
              type="button"
              className={`${BOTAO_SECUNDARIO} text-danger`}
              disabled={pendente}
              onClick={() => revogar.mutate()}
            >
              Revogar link
            </button>
          )}
        </div>
      </div>
    </Card>
  );
}

function MembrosDaLiga({ liga }: { liga: LigaAdmin }) {
  const queryClient = useQueryClient();
  const membros = useQuery(membrosQuery(liga.id));
  const usuarios = useQuery({
    queryKey: ['admin', 'usuarios'],
    queryFn: ({ signal }) => listarUsuarios(signal),
  });
  const [escolhido, setEscolhido] = useState('');
  const aoMudar = () => {
    setEscolhido('');
    void queryClient.invalidateQueries({ queryKey: LIGAS_KEY });
  };
  const adicionar = useMutation({
    mutationFn: (usuarioId: number) => adicionarMembro(liga.id, usuarioId),
    onSuccess: aoMudar,
  });
  const remover = useMutation({
    mutationFn: (usuarioId: number) => removerMembro(liga.id, usuarioId),
    onSuccess: aoMudar,
  });

  if (membros.isPending) return <EstadoSessao />;
  if (membros.isError) return <EstadoSessao erro onRetry={() => void membros.refetch()} />;

  const dentro = new Set(membros.data.map((m) => m.usuarioId));
  const fora = (usuarios.data ?? []).filter(
    (u) => !dentro.has(u.id) && u.situacao !== 'DESATIVADO',
  );
  const erro = adicionar.error ?? remover.error;

  return (
    <Card title={`Membros (${membros.data.length})`}>
      <div className="flex flex-col gap-4">
        {erro && (
          <Aviso tipo="erro">{mensagemDeErro(erro, 'Não foi possível mudar os membros.')}</Aviso>
        )}
        <ul aria-label="Membros" className="flex flex-col">
          {membros.data.map((m) => (
            <li
              key={m.usuarioId}
              className="flex items-center justify-between gap-3 border-t border-border py-2 first:border-t-0"
            >
              <span className="min-w-0">
                <span className="block font-semibold break-words">{m.nome}</span>
                <span className="block text-xs break-words text-text-muted">
                  {m.time ?? 'Ainda sem time'}
                </span>
              </span>
              <button
                type="button"
                className="min-h-touch shrink-0 px-2 text-sm font-semibold text-danger disabled:opacity-60"
                aria-label={`Remover ${m.nome}`}
                disabled={remover.isPending}
                onClick={() => {
                  if (window.confirm(`Tirar ${m.nome} da liga? O time e os pontos continuam.`)) {
                    remover.mutate(m.usuarioId);
                  }
                }}
              >
                Remover
              </button>
            </li>
          ))}
        </ul>
        {fora.length > 0 && (
          <div className="flex flex-col gap-2">
            <Selecao
              label="Incluir participante"
              value={escolhido}
              onChange={(e) => setEscolhido(e.target.value)}
            >
              <option value="">Escolha…</option>
              {fora.map((u) => (
                <option key={u.id} value={u.id}>
                  {u.nome}
                </option>
              ))}
            </Selecao>
            <button
              type="button"
              className={BOTAO_SECUNDARIO}
              disabled={!escolhido || adicionar.isPending}
              onClick={() => adicionar.mutate(Number(escolhido))}
            >
              Incluir na liga
            </button>
          </div>
        )}
      </div>
    </Card>
  );
}

function PainelLiga({ liga }: { liga: LigaAdmin }) {
  const queryClient = useQueryClient();
  const editar = useMutation({
    mutationFn: (dados: DadosLiga) => editarLiga(liga.id, dados),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: LIGAS_KEY }),
  });

  return (
    <section aria-label={`Liga ${liga.nome}`} className="flex flex-col gap-4">
      <Card title={liga.nome}>
        <div className="flex flex-col gap-4">
          {editar.isError && (
            <Aviso tipo="erro">{mensagemDeErro(editar.error, 'Não foi possível salvar.')}</Aviso>
          )}
          {editar.isSuccess && <Aviso tipo="sucesso">Liga salva.</Aviso>}
          <FormLiga
            inicial={liga}
            rotulo="Salvar"
            pendente={editar.isPending}
            onSalvar={(dados) => editar.mutate(dados)}
          />
        </div>
      </Card>
      <ConviteDaLiga liga={liga} />
      <MembrosDaLiga liga={liga} />
    </section>
  );
}

/** Gestão da liga pelo ADMIN: criar, editar, link de convite e membros. */
export function GestaoLigaPage() {
  const queryClient = useQueryClient();
  const ligas = useQuery(ligasAdminQuery);
  const criar = useMutation({
    mutationFn: criarLiga,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: LIGAS_KEY }),
  });

  return (
    <>
      <Link
        to="/liga"
        className="mb-2 inline-flex min-h-touch items-center gap-1 text-sm font-semibold text-primary"
      >
        <ArrowLeft size={16} aria-hidden="true" />
        Liga
      </Link>
      <PageHeader title="Gestão da liga">
        Pontos corridos: vale a soma das rodadas da temporada.
      </PageHeader>
      <div className="flex max-w-2xl flex-col gap-6">
        {ligas.isPending && <EstadoSessao />}
        {ligas.isError && <EstadoSessao erro onRetry={() => void ligas.refetch()} />}
        {ligas.data?.length === 0 && (
          <Card title="Criar a liga do grupo">
            <div className="flex flex-col gap-4">
              {criar.isError && (
                <Aviso tipo="erro">
                  {mensagemDeErro(criar.error, 'Não foi possível criar a liga.')}
                </Aviso>
              )}
              <FormLiga
                inicial={{ nome: '', desempate: PADRAO }}
                rotulo="Criar liga"
                pendente={criar.isPending}
                onSalvar={(dados) => criar.mutate(dados)}
              />
            </div>
          </Card>
        )}
        {ligas.data?.map((l) => (
          <PainelLiga key={l.id} liga={l} />
        ))}
      </div>
    </>
  );
}
