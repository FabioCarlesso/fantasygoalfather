import { LogIn } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, Navigate, useLocation, useSearchParams } from 'react-router';
import { ApiError, mensagemDeErro } from '../api/client';
import { URL_LOGIN_GOOGLE } from '../api/conta';
import { useLogin, useMe, useOpcoesLogin } from '../auth/useMe';
import { Aviso, BOTAO_PRIMARIO, BOTAO_SECUNDARIO, Campo } from '../components/Form';
import { PageHeader } from '../components/PageHeader';

/** Erros do login com Google, que volta para /login?erro=... */
const ERROS_GOOGLE: Record<string, string> = {
  'nao-convidado':
    'Seu e-mail do Google não está cadastrado na liga. Peça ao administrador para cadastrar você ou entre com usuário e senha.',
  desativado: 'Sua conta está desativada. Fale com o administrador da liga.',
  falha: 'Não foi possível entrar com o Google. Tente de novo.',
};

function mensagemDoLogin(erro: unknown): string {
  if (erro instanceof ApiError && erro.status === 401) return 'Usuário ou senha inválidos.';
  return mensagemDeErro(erro, 'Não foi possível entrar. Tente de novo.');
}

export function LoginPage() {
  const [params] = useSearchParams();
  const location = useLocation();
  const { data: usuario } = useMe();
  const { data: opcoes } = useOpcoesLogin();
  const entrar = useLogin();
  const [identificador, setIdentificador] = useState('');
  const [senha, setSenha] = useState('');

  const destino = (location.state as { de?: string } | null)?.de ?? '/';
  if (usuario) return <Navigate to={destino} replace />;

  const codigoErro = params.get('erro');
  const erroGoogle = codigoErro ? (ERROS_GOOGLE[codigoErro] ?? ERROS_GOOGLE.falha) : null;

  function enviar(evento: FormEvent<HTMLFormElement>) {
    evento.preventDefault();
    entrar.mutate({ usuario: identificador.trim(), senha });
  }

  return (
    // A marca (logo e nome) vem do PublicLayout.
    <section className="flex flex-col gap-5">
      <PageHeader title="Entrar">
        O Goalfather é fechado para a liga da Garela. Entre com o usuário e a senha que você criou
        pelo link do administrador.
      </PageHeader>

      {entrar.isError ? (
        <Aviso tipo="erro">{mensagemDoLogin(entrar.error)}</Aviso>
      ) : (
        erroGoogle && <Aviso tipo="erro">{erroGoogle}</Aviso>
      )}

      <form onSubmit={enviar} className="flex flex-col gap-4" noValidate>
        <Campo
          label="Usuário ou e-mail"
          name="usuario"
          autoComplete="username"
          autoCapitalize="none"
          spellCheck={false}
          required
          value={identificador}
          onChange={(e) => setIdentificador(e.target.value)}
        />
        <Campo
          label="Senha"
          name="senha"
          type="password"
          autoComplete="current-password"
          required
          value={senha}
          onChange={(e) => setSenha(e.target.value)}
        />
        <button
          type="submit"
          className={BOTAO_PRIMARIO}
          disabled={entrar.isPending || !identificador.trim() || !senha}
        >
          <LogIn size={20} aria-hidden="true" />
          {entrar.isPending ? 'Entrando…' : 'Entrar'}
        </button>
      </form>

      <p className="text-sm text-text-muted">
        Esqueceu a senha? Peça um novo link ao administrador da liga.
      </p>

      {opcoes?.google && (
        <>
          <div className="flex items-center gap-3 text-sm text-text-muted" aria-hidden="true">
            <span className="h-px flex-1 bg-border" />
            ou
            <span className="h-px flex-1 bg-border" />
          </div>
          <a href={URL_LOGIN_GOOGLE} className={BOTAO_SECUNDARIO}>
            Entrar com Google
          </a>
        </>
      )}

      <p className="flex flex-wrap gap-x-4 gap-y-2 text-sm text-text-muted">
        <Link to="/sobre" className="underline">
          O que é o Goalfather
        </Link>
        <Link to="/privacidade" className="underline">
          Política de privacidade
        </Link>
      </p>
    </section>
  );
}
