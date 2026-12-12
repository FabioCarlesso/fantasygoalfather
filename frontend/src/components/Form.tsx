import { useId, type ComponentPropsWithoutRef, type ReactNode } from 'react';

/** Classes dos botões do design system. */
export const BOTAO_PRIMARIO =
  'flex min-h-touch items-center justify-center gap-2 rounded-md bg-primary px-5 font-semibold text-on-primary shadow-sm transition-shadow hover:shadow-md disabled:opacity-60';
export const BOTAO_SECUNDARIO =
  'flex min-h-touch items-center justify-center gap-2 rounded-md border border-border bg-surface px-4 font-semibold text-text transition-colors hover:bg-surface-2 disabled:opacity-60';

const CLASSE_CAMPO =
  'min-h-touch w-full rounded-md border border-border bg-surface px-3 text-text shadow-sm focus:border-primary focus:outline-2 focus:outline-primary';

type CampoProps = { label: string; dica?: ReactNode } & ComponentPropsWithoutRef<'input'>;

/** Campo de texto com rótulo e dica opcional. */
export function Campo({ label, dica, className, ...props }: CampoProps) {
  const id = useId();
  const idDica = `${id}-dica`;
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-sm font-semibold text-text">
        {label}
      </label>
      <input
        id={id}
        aria-describedby={dica ? idDica : undefined}
        className={`${CLASSE_CAMPO} ${className ?? ''}`}
        {...props}
      />
      {dica && (
        <p id={idDica} className="text-xs text-text-muted">
          {dica}
        </p>
      )}
    </div>
  );
}

type SelecaoProps = {
  label: string;
  /** Rótulo ao lado do campo, numa linha só. */
  inline?: boolean;
  children: ReactNode;
} & ComponentPropsWithoutRef<'select'>;

export function Selecao({ label, inline, children, className, ...props }: SelecaoProps) {
  const id = useId();
  return (
    <div className={inline ? 'flex items-center gap-2' : 'flex flex-col gap-1'}>
      <label htmlFor={id} className="text-sm font-semibold text-text">
        {label}
      </label>
      <select id={id} className={`${CLASSE_CAMPO} ${className ?? ''}`} {...props}>
        {children}
      </select>
    </div>
  );
}

/** Mensagem de erro (role=alert) ou de sucesso (role=status). */
export function Aviso({ tipo, children }: { tipo: 'erro' | 'sucesso'; children: ReactNode }) {
  return (
    <p
      role={tipo === 'erro' ? 'alert' : 'status'}
      className={`rounded-lg border bg-surface p-4 text-sm text-text shadow-sm ${
        tipo === 'erro' ? 'border-danger' : 'border-success'
      }`}
    >
      {children}
    </p>
  );
}
