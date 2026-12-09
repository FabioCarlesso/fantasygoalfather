interface LogoProps {
  className?: string;
}

/** Marca do Goalfather (cópia de docs/design/logo.svg, rascunho da #35). */
export function Logo({ className }: LogoProps) {
  return <img src="/logo.svg" alt="" aria-hidden="true" className={className} />;
}
