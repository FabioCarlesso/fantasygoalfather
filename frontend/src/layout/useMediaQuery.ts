import { useCallback, useSyncExternalStore } from 'react';

/** Largura a partir da qual o app usa o layout web (barra lateral). Igual ao protótipo da #35. */
export const WEB_BREAKPOINT_PX = 900;
export const WEB_MEDIA_QUERY = `(min-width: ${WEB_BREAKPOINT_PX}px)`;

function getMediaQueryList(query: string): MediaQueryList | null {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(query)
    : null;
}

/** Acompanha uma media query e re-renderiza quando ela muda (sem recarregar a página). */
export function useMediaQuery(query: string): boolean {
  const subscribe = useCallback(
    (onChange: () => void) => {
      const mql = getMediaQueryList(query);
      mql?.addEventListener('change', onChange);
      return () => mql?.removeEventListener('change', onChange);
    },
    [query],
  );
  return useSyncExternalStore(
    subscribe,
    () => getMediaQueryList(query)?.matches ?? false,
    () => false,
  );
}

/** `true` em telas ≥ 900 px (web); `false` no celular. */
export function useIsWeb(): boolean {
  return useMediaQuery(WEB_MEDIA_QUERY);
}
