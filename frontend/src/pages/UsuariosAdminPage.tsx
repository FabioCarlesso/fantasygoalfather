import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, UserPlus } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { mensagemDeErro } from '../api/client';
import type { Papel } from '../api/conta';
import {
  criarUsuario,
  desativarUsuario,
  editarUsuario,
  gerarLink,
  listarUsuarios,
  reativarUsuario,
  type DadosUsuario,
  type LinkAcesso,
  type Situacao,
  type UsuarioAdmin,
} from '../api/usuarios';
import { ME_QUERY_KEY, useMe } from '../auth/useMe';
import { Card } from '../components/Card';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo, Selecao } from '../components/Form';
import { LinkAcessoCard } from '../components/LinkAcessoCard';
import { PageHeader } from '../components/PageHeader';

const USUARIOS_KEY = ['admin', 'usuarios'] as const;

const SITUACOES: Record<Situacao, { rotulo: string; classe: string }> = {
  AGUARDANDO_ATIVACAO: { rotulo: 'Aguardando ativação', classe: 'border-warning text-warning' },
  ATIVO: { rotulo: 'Ativo', classe: 'border-success text-success' },
  DESATIVADO: { rotulo: 'Desativado', classe: 'border-danger text-danger' },
};

const VAZIO: DadosUsuario = { nome: '', login: '', email: '', papel: 'USER' };

function dadosDe(u: UsuarioAdmin): DadosUsuario {
  return { nome: u.nome, login: u.login ?? '', email: u.email ?? '', papel: u.papel };
}

/** Formulário de cadastro e edição de participante. */
function FormUsuario({
  inicial,
  rotulo,
  pendente,
  onSalvar,
  onCancelar,
}: {
  inicial: DadosUsuario;
  rotulo: string;
  pendente: boolean;
  onSalvar: (dados: DadosUsuario) => void;
  onCancelar: () => void;
}) {
  const [dados, setDados] = useState(inicial);
  const mudar = (campo: keyof DadosUsuario) => (valor: string) =>
    setDados((d) => ({ ...d, [campo]: valor }));

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    onSalvar({
      nome: dados.nome.trim(),
      login: dados.login.trim().toLowerCase(),
      email: dados.email.trim(),
      papel: dados.papel,
    });
  }

  return (
    <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
      <Campo
        label="Nome"
        required
        value={dados.nome}
        onChange={(e) => mudar('nome')(e.target.value)}
      />
      <Campo
        label="Usuário"
        autoCapitalize="none"
        spellCheck={false}
        dica="Para entrar com senha. De 3 a 40 caracteres: letras minúsculas, números, ponto, hífen ou sublinhado."
        value={dados.login}
        onChange={(e) => mudar('login')(e.target.value)}
      />
      <Campo
        label="E-mail (opcional)"
        type="email"
        autoCapitalize="none"
        dica="Com um Gmail, a pessoa também pode entrar pelo Google."
        value={dados.email}
        onChange={(e) => mudar('email')(e.target.value)}
      />
      <Selecao
        label="Papel"
        value={dados.papel}
        onChange={(e) => mudar('papel')(e.target.value as Papel)}
      >
        <option value="USER">Participante</option>
        <option value="ADMIN">Administrador</option>
      </Selecao>
      <div className="flex flex-wrap gap-2">
        <button
          type="submit"
          className={BOTAO_PRIMARIO}
          disabled={pendente || !dados.nome.trim() || (!dados.login.trim() && !dados.email.trim())}
        >
          {pendente ? 'Salvando…' : rotulo}
        </button>
        <button type="button" onClick={onCancelar} className={BOTAO_SECUNDARIO}>
          Cancelar
        </button>
      </div>
    </form>
  );
}

function formatarData(iso: string | null): string {
  return iso
    ? new Date(iso).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
    : 'nunca';
}

/** Gestão dos participantes da liga (ADMIN): cadastrar, editar, desativar e gerar links. */
export function UsuariosAdminPage() {
  const queryClient = useQueryClient();
  const { data: eu } = useMe();
  const usuarios = useQuery({
    queryKey: USUARIOS_KEY,
    queryFn: ({ signal }) => listarUsuarios(signal),
  });
  const [criando, setCriando] = useState(false);
  const [editandoId, setEditandoId] = useState<number | null>(null);
  const [linkGerado, setLinkGerado] = useState<{ nome: string; link: LinkAcesso } | null>(null);
  const [erro, setErro] = useState<string | null>(null);

  const atualizarLista = () => queryClient.invalidateQueries({ queryKey: USUARIOS_KEY });
  const aoFalhar = (e: unknown) => setErro(mensagemDeErro(e, 'Não foi possível salvar.'));

  const criar = useMutation({
    mutationFn: criarUsuario,
    onMutate: () => setErro(null),
    onSuccess: ({ usuario, link }) => {
      setCriando(false);
      setLinkGerado({ nome: usuario.nome, link });
      void atualizarLista();
    },
    onError: aoFalhar,
  });
  const editar = useMutation({
    mutationFn: ({ id, dados }: { id: number; dados: DadosUsuario }) => editarUsuario(id, dados),
    onMutate: () => setErro(null),
    onSuccess: (_, { id }) => {
      setEditandoId(null);
      void atualizarLista();
      // Editou a si mesmo: o menu do usuário e "Minha conta" mostram os dados novos.
      if (id === eu?.id) void queryClient.invalidateQueries({ queryKey: ME_QUERY_KEY });
    },
    onError: aoFalhar,
  });
  const acao = useMutation({
    mutationFn: ({ id, tipo }: { id: number; tipo: 'desativar' | 'reativar' | 'link' }) =>
      tipo === 'desativar'
        ? desativarUsuario(id).then(() => null)
        : tipo === 'reativar'
          ? reativarUsuario(id).then(() => null)
          : gerarLink(id),
    onMutate: () => setErro(null),
    onSuccess: (resultado) => {
      if (resultado) setLinkGerado({ nome: resultado.usuario.nome, link: resultado.link });
      void atualizarLista();
    },
    onError: aoFalhar,
  });

  return (
    <>
      <Link
        to="/admin"
        className="mb-2 inline-flex min-h-touch items-center gap-1 text-sm font-semibold text-primary"
      >
        <ArrowLeft size={16} aria-hidden="true" />
        Administração
      </Link>
      <PageHeader title="Participantes">
        Cadastre cada pessoa e mande o link de acesso pelo WhatsApp. Com o link, ela cria a própria
        senha.
      </PageHeader>

      <div className="flex max-w-2xl flex-col gap-4">
        {erro && <Aviso tipo="erro">{erro}</Aviso>}

        {linkGerado && (
          <LinkAcessoCard
            nome={linkGerado.nome}
            link={linkGerado.link}
            onFechar={() => setLinkGerado(null)}
          />
        )}

        {criando ? (
          <Card title="Novo participante">
            <FormUsuario
              inicial={VAZIO}
              rotulo="Cadastrar e gerar link"
              pendente={criar.isPending}
              onSalvar={(dados) => criar.mutate(dados)}
              onCancelar={() => setCriando(false)}
            />
          </Card>
        ) : (
          <button
            type="button"
            className={BOTAO_PRIMARIO}
            onClick={() => {
              setCriando(true);
              setErro(null);
            }}
          >
            <UserPlus size={20} aria-hidden="true" />
            Novo participante
          </button>
        )}

        {usuarios.isPending && (
          <p role="status" className="py-4 text-center text-sm text-text-muted">
            Carregando…
          </p>
        )}
        {usuarios.isError && (
          <Aviso tipo="erro">Não foi possível carregar os participantes. Tente de novo.</Aviso>
        )}

        <ul className="flex flex-col gap-3" aria-label="Participantes">
          {usuarios.data?.map((u) => {
            const situacao = SITUACOES[u.situacao];
            const souEu = u.id === eu?.id;
            return (
              <li key={u.id}>
                <Card as="article" aria-label={u.nome}>
                  {editandoId === u.id ? (
                    <FormUsuario
                      inicial={dadosDe(u)}
                      rotulo="Salvar"
                      pendente={editar.isPending}
                      onSalvar={(dados) => editar.mutate({ id: u.id, dados })}
                      onCancelar={() => setEditandoId(null)}
                    />
                  ) : (
                    <>
                      <div className="flex flex-wrap items-start justify-between gap-2">
                        <div className="min-w-0">
                          <h2 className="truncate text-lg font-semibold text-text">
                            {u.nome}
                            {souEu && <span className="text-sm text-text-muted"> (você)</span>}
                          </h2>
                          <p className="text-sm break-all text-text-muted">
                            {[u.login && `@${u.login}`, u.email].filter(Boolean).join(' · ')}
                          </p>
                        </div>
                        <div className="flex flex-wrap gap-1 text-xs font-semibold">
                          {u.papel === 'ADMIN' && (
                            <span className="rounded-full border border-primary px-2 py-0.5 text-primary">
                              Administrador
                            </span>
                          )}
                          <span className={`rounded-full border px-2 py-0.5 ${situacao.classe}`}>
                            {situacao.rotulo}
                          </span>
                        </div>
                      </div>
                      <p className="mt-2 text-xs text-text-muted">
                        Último acesso: {formatarData(u.ultimoAcesso)}
                      </p>
                      <div className="mt-3 flex flex-wrap gap-2">
                        <button
                          type="button"
                          className={BOTAO_SECUNDARIO}
                          onClick={() => {
                            setEditandoId(u.id);
                            setErro(null);
                          }}
                        >
                          Editar
                        </button>
                        {u.situacao !== 'DESATIVADO' && (
                          <button
                            type="button"
                            className={BOTAO_SECUNDARIO}
                            disabled={acao.isPending}
                            onClick={() => acao.mutate({ id: u.id, tipo: 'link' })}
                          >
                            {u.temSenha ? 'Gerar link de nova senha' : 'Gerar novo link'}
                          </button>
                        )}
                        {u.situacao === 'DESATIVADO' ? (
                          <button
                            type="button"
                            className={BOTAO_SECUNDARIO}
                            disabled={acao.isPending}
                            onClick={() => acao.mutate({ id: u.id, tipo: 'reativar' })}
                          >
                            Reativar
                          </button>
                        ) : (
                          !souEu && (
                            <button
                              type="button"
                              className={`${BOTAO_SECUNDARIO} text-danger`}
                              disabled={acao.isPending}
                              onClick={() => {
                                if (
                                  window.confirm(
                                    `Desativar ${u.nome}? A pessoa perde o acesso na hora.`,
                                  )
                                ) {
                                  acao.mutate({ id: u.id, tipo: 'desativar' });
                                }
                              }}
                            >
                              Desativar
                            </button>
                          )
                        )}
                      </div>
                    </>
                  )}
                </Card>
              </li>
            );
          })}
        </ul>
      </div>
    </>
  );
}
