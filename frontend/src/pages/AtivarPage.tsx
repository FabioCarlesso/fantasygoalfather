import { useQuery } from '@tanstack/react-query';
import { KeyRound } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { ApiError, mensagemDeErro } from '../api/client';
import { consultarAtivacao } from '../api/conta';
import { TAMANHO_MINIMO_SENHA, validarNovaSenha } from '../auth/senha';
import { useAtivar } from '../auth/useMe';
import { Aviso, BOTAO_PRIMARIO, Campo } from '../components/Form';
import { PageHeader } from '../components/PageHeader';

const LINK_INVALIDO = 'Este link não vale mais. Peça um novo ao administrador da liga.';

/** Tela do link de ativação (/ativar?token=...): o participante cria a senha e já entra. */
export function AtivarPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const navigate = useNavigate();
  const link = useQuery({
    queryKey: ['ativacao', token],
    queryFn: ({ signal }) => consultarAtivacao(token, signal),
    enabled: token !== '',
    retry: false,
    staleTime: Infinity,
  });
  const ativar = useAtivar();
  const [senha, setSenha] = useState('');
  const [confirmacao, setConfirmacao] = useState('');
  const [erroLocal, setErroLocal] = useState<string | null>(null);

  const linkInvalido =
    token === '' || (link.error instanceof ApiError && link.error.status === 404);
  if (linkInvalido) {
    return (
      <section className="flex flex-col gap-5">
        <PageHeader title="Link inválido">{LINK_INVALIDO}</PageHeader>
        <Link to="/login" className={BOTAO_PRIMARIO}>
          Ir para o login
        </Link>
      </section>
    );
  }
  if (link.isPending) {
    return (
      <p role="status" className="py-8 text-center text-sm text-text-muted">
        Carregando…
      </p>
    );
  }
  if (link.isError) {
    return <Aviso tipo="erro">Não foi possível falar com o servidor. Tente de novo.</Aviso>;
  }

  const dono = link.data;

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    const problema = validarNovaSenha(senha, confirmacao);
    setErroLocal(problema);
    if (problema) return;
    ativar.mutate({ token, senha }, { onSuccess: () => navigate('/', { replace: true }) });
  }

  const erro =
    erroLocal ??
    (ativar.isError
      ? ativar.error instanceof ApiError && ativar.error.status === 404
        ? LINK_INVALIDO
        : mensagemDeErro(ativar.error, 'Não foi possível salvar a senha. Tente de novo.')
      : null);

  return (
    <section className="flex flex-col gap-5">
      <PageHeader title={dono.temSenha ? 'Nova senha' : 'Criar senha'}>
        Olá, {dono.nome}! Para entrar, use o usuário{' '}
        <strong className="text-text">{dono.login ?? dono.email}</strong> e a senha que você criar
        agora.
      </PageHeader>

      {erro && <Aviso tipo="erro">{erro}</Aviso>}

      <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
        {/* Ajuda o gerenciador de senhas a associar a senha ao usuário. */}
        <input
          type="text"
          name="usuario"
          autoComplete="username"
          value={dono.login ?? dono.email ?? ''}
          readOnly
          hidden
        />
        <Campo
          label="Senha"
          name="senha"
          type="password"
          autoComplete="new-password"
          dica={`Pelo menos ${TAMANHO_MINIMO_SENHA} caracteres.`}
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
        />
        <Campo
          label="Confirme a senha"
          name="confirmacao"
          type="password"
          autoComplete="new-password"
          value={confirmacao}
          onChange={(e) => setConfirmacao(e.target.value)}
        />
        <button type="submit" className={BOTAO_PRIMARIO} disabled={ativar.isPending}>
          <KeyRound size={20} aria-hidden="true" />
          {ativar.isPending ? 'Salvando…' : 'Salvar senha e entrar'}
        </button>
      </form>
    </section>
  );
}
