import { Monitor, Moon, Sun, type LucideIcon } from 'lucide-react';
import type { Theme } from '../theme/theme';
import { useTheme } from '../theme/useTheme';

const OPTIONS: { value: Theme; label: string; Icon: LucideIcon }[] = [
  { value: 'light', label: 'Tema claro', Icon: Sun },
  { value: 'dark', label: 'Tema escuro', Icon: Moon },
  { value: 'system', label: 'Tema do sistema', Icon: Monitor },
];

const OPTION_BY_VALUE = Object.fromEntries(OPTIONS.map((o) => [o.value, o])) as Record<
  Theme,
  (typeof OPTIONS)[number]
>;

/** Ordem do botão compacto: claro → escuro → sistema → claro. */
const NEXT: Record<Theme, Theme> = { light: 'dark', dark: 'system', system: 'light' };

interface ThemeToggleProps {
  /** Um único botão que alterna claro → escuro → sistema (cabeçalho do celular, onde falta espaço). */
  compact?: boolean;
}

export function ThemeToggle({ compact = false }: ThemeToggleProps) {
  const [theme, setTheme] = useTheme();

  if (compact) {
    const atual = OPTION_BY_VALUE[theme];
    const proximo = OPTION_BY_VALUE[NEXT[theme]];
    return (
      <button
        type="button"
        aria-label={`${atual.label}. Trocar para ${proximo.label.toLowerCase()}`}
        title={`${atual.label} (toque para trocar)`}
        onClick={() => setTheme(proximo.value)}
        className="flex size-touch shrink-0 items-center justify-center rounded-full border border-border bg-surface-2 text-text-muted transition-colors hover:text-text"
      >
        <atual.Icon size={18} aria-hidden="true" />
      </button>
    );
  }

  return (
    <div
      role="group"
      aria-label="Tema"
      className="flex items-center rounded-full border border-border bg-surface-2 p-1"
    >
      {OPTIONS.map(({ value, label, Icon }) => (
        <button
          key={value}
          type="button"
          aria-label={label}
          title={label}
          aria-pressed={theme === value}
          onClick={() => setTheme(value)}
          className="flex size-touch items-center justify-center rounded-full text-text-muted transition-colors hover:text-text aria-pressed:bg-surface aria-pressed:text-primary aria-pressed:shadow-sm"
        >
          <Icon size={18} aria-hidden="true" />
        </button>
      ))}
    </div>
  );
}
