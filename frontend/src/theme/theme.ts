export type Theme = 'light' | 'dark' | 'system';

export const THEME_STORAGE_KEY = 'goalfather:tema';

export function readStoredTheme(): Theme {
  try {
    const value = localStorage.getItem(THEME_STORAGE_KEY);
    return value === 'light' || value === 'dark' ? value : 'system';
  } catch {
    return 'system';
  }
}

/** Aplica o tema no <html> (data-theme) e persiste a escolha. "system" remove o atributo. */
export function applyTheme(theme: Theme): void {
  const root = document.documentElement;
  try {
    if (theme === 'system') {
      delete root.dataset.theme;
      localStorage.removeItem(THEME_STORAGE_KEY);
    } else {
      root.dataset.theme = theme;
      localStorage.setItem(THEME_STORAGE_KEY, theme);
    }
  } catch {
    // localStorage indisponível (modo privado etc.): o tema vale só para a sessão.
  }
}
