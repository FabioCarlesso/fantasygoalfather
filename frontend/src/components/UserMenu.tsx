import { LogOut } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import { useLogout, useMe } from '../auth/useMe';
import { useIsWeb } from '../layout/useMediaQuery';

function iniciais(nome: string): string {
  const partes = nome.trim().split(/\s+/);
  const primeira = partes[0]?.[0] ?? '';
  const ultima = partes.length > 1 ? (partes[partes.length - 1]?.[0] ?? '') : '';
  return (primeira + ultima).toUpperCase();
}

/**
 * Foto (ou iniciais) e nome do usuário logado, com link para "Minha conta", e o botão Sair. Não
 * renderiza nada sem sessão. Sem `mostrarNome`, o nome aparece só na web: no celular a barra de
 * cima não tem espaço.
 */
export function UserMenu({ mostrarNome }: { mostrarNome?: boolean }) {
  const isWeb = useIsWeb();
  const exibirNome = mostrarNome ?? isWeb;
  const { data: usuario } = useMe();
  const sair = useLogout();
  const navigate = useNavigate();

  if (!usuario) return null;

  return (
    <div className="flex min-w-0 items-center gap-2">
      <Link
        to="/conta"
        aria-label={`Minha conta: ${usuario.nome}`}
        title="Minha conta"
        className="flex min-h-touch min-w-0 items-center gap-2 rounded-full"
      >
        {usuario.foto ? (
          <img
            src={usuario.foto}
            alt=""
            referrerPolicy="no-referrer"
            className="size-9 shrink-0 rounded-full border border-border object-cover"
          />
        ) : (
          <span
            aria-hidden="true"
            className="flex size-9 shrink-0 items-center justify-center rounded-full bg-surface-2 text-xs font-semibold text-text-muted"
          >
            {iniciais(usuario.nome)}
          </span>
        )}
        <span className={exibirNome ? 'truncate text-sm font-semibold text-text' : 'sr-only'}>
          {usuario.nome}
        </span>
      </Link>
      <button
        type="button"
        aria-label="Sair"
        title="Sair"
        disabled={sair.isPending}
        onClick={() => sair.mutate(undefined, { onSettled: () => navigate('/login') })}
        className="flex size-touch shrink-0 items-center justify-center rounded-full text-text-muted transition-colors hover:text-danger disabled:opacity-60"
      >
        <LogOut size={18} aria-hidden="true" />
      </button>
    </div>
  );
}
