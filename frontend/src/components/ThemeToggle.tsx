import { Monitor, Moon, Sun, type LucideIcon } from 'lucide-react';
import type { Theme } from '../theme/theme';
import { useTheme } from '../theme/useTheme';

const OPTIONS: { value: Theme; label: string; Icon: LucideIcon }[] = [
  { value: 'light', label: 'Tema claro', Icon: Sun },
  { value: 'dark', label: 'Tema escuro', Icon: Moon },
  { value: 'system', label: 'Tema do sistema', Icon: Monitor },
];

export function ThemeToggle() {
  const [theme, setTheme] = useTheme();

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
