import type { ComponentPropsWithoutRef, ElementType, ReactNode } from 'react';

type CardProps<T extends ElementType> = {
  /** Elemento HTML do cartão (padrão `section`). */
  as?: T;
  /** Título opcional, renderizado como `h2`. */
  title?: ReactNode;
  children: ReactNode;
} & Omit<ComponentPropsWithoutRef<T>, 'as' | 'title' | 'children'>;

/** Superfície padrão do design system: fundo `surface`, borda, raio e sombra. */
export function Card<T extends ElementType = 'section'>({
  as,
  title,
  children,
  className,
  ...rest
}: CardProps<T>) {
  const Tag: ElementType = as ?? 'section';
  return (
    <Tag
      className={`min-w-0 rounded-lg border border-border bg-surface p-4 shadow-sm ${className ?? ''}`}
      {...rest}
    >
      {title && <h2 className="mb-3 text-lg font-semibold text-text">{title}</h2>}
      {children}
    </Tag>
  );
}
