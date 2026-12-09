import { act } from '@testing-library/react';
import { vi } from 'vitest';

/**
 * Simula a largura da janela para o `matchMedia` (o jsdom não implementa media queries).
 * Suporta `(min-width: Npx)` e `(max-width: Npx)`. Devolve `resize(width)`, que dispara
 * `change` nos listeners, como o navegador faz ao redimensionar.
 */
export function mockViewport(initialWidth: number) {
  let width = initialWidth;
  const listas: { query: string; mql: MediaQueryList; listeners: Set<() => void> }[] = [];

  const avalia = (query: string) => {
    const min = /min-width:\s*(\d+)px/.exec(query);
    const max = /max-width:\s*(\d+)px/.exec(query);
    return (!min || width >= Number(min[1])) && (!max || width <= Number(max[1]));
  };

  const matchMedia = vi.fn((query: string) => {
    const listeners = new Set<() => void>();
    const mql = {
      media: query,
      get matches() {
        return avalia(query);
      },
      onchange: null,
      addEventListener: (_: string, fn: () => void) => listeners.add(fn),
      removeEventListener: (_: string, fn: () => void) => listeners.delete(fn),
      addListener: (fn: () => void) => listeners.add(fn),
      removeListener: (fn: () => void) => listeners.delete(fn),
      dispatchEvent: () => true,
    } as unknown as MediaQueryList;
    listas.push({ query, mql, listeners });
    return mql;
  });
  vi.stubGlobal('matchMedia', matchMedia);

  return {
    resize(novaLargura: number) {
      act(() => {
        width = novaLargura;
        for (const { listeners } of listas) listeners.forEach((fn) => fn());
      });
    },
  };
}
