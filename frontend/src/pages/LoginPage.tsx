import { LogIn } from 'lucide-react';
import { Navigate, useSearchParams } from 'react-router';
import { URL_LOGIN_GOOGLE } from '../api/conta';
import { useMe } from '../auth/useMe';
import { Logo } from '../components/Logo';
import { PageHeader } from '../components/PageHeader';

const ERROS: Record<string, string> = {
  'nao-convidado':
    'Seu e-mail não está na lista de convidados da liga. Peça um convite ao administrador e tente de novo com a mesma conta Google.',
  falha: 'Não foi possível entrar com o Google. Tente de novo.',
};

export function LoginPage() {
  const [params] = useSearchParams();
  const { data: usuario } = useMe();

  if (usuario) return <Navigate to="/" replace />;

  const codigoErro = params.get('erro');
  const erro = codigoErro ? (ERROS[codigoErro] ?? ERROS.falha) : null;

  return (
    <section className="mx-auto max-w-sm">
      <Logo className="mb-4 size-16" />
      <PageHeader title="Entrar">
        O Goalfather é fechado para a liga da Garela. Entre com a conta Google em que você recebeu o
        convite.
      </PageHeader>

      {erro && (
        <p
          role="alert"
          className="mb-5 rounded-lg border border-danger bg-surface p-4 text-sm text-text shadow-sm"
        >
          {erro}
        </p>
      )}

      <a
        href={URL_LOGIN_GOOGLE}
        className="flex min-h-touch w-full items-center justify-center gap-2 rounded-md bg-primary px-5 font-semibold text-on-primary shadow-sm transition-shadow hover:shadow-md"
      >
        <LogIn size={20} aria-hidden="true" />
        Entrar com Google
      </a>
    </section>
  );
}
