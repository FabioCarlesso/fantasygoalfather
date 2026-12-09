/**
 * URL base do backend. Vazia por padrão: o front chama a API pela mesma origem e o servidor do
 * front (Vite em dev, nginx em produção) faz proxy de /api, /actuator, /oauth2, /login/oauth2 e
 * /logout para o Spring Boot. Assim o cookie de sessão é first-party.
 */
export const API_URL = (import.meta.env.VITE_API_URL ?? '').replace(/\/+$/, '');

export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

const METODOS_SEGUROS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** Token CSRF que o Spring grava no cookie XSRF-TOKEN (legível pelo JS de propósito). */
export function csrfToken(): string | undefined {
  const cookie = document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='));
  return cookie ? decodeURIComponent(cookie.slice('XSRF-TOKEN='.length)) : undefined;
}

/**
 * Faz uma requisição à API (com o cookie de sessão) e devolve o corpo JSON tipado.
 * Requisições que alteram estado levam o cabeçalho X-XSRF-TOKEN. Lança ApiError em respostas não-2xx.
 */
export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const metodo = (init?.method ?? 'GET').toUpperCase();
  const token = METODOS_SEGUROS.has(metodo) ? undefined : csrfToken();
  const response = await fetch(`${API_URL}${path}`, {
    credentials: 'same-origin',
    ...init,
    headers: {
      Accept: 'application/json',
      ...(token ? { 'X-XSRF-TOKEN': token } : {}),
      ...init?.headers,
    },
  });
  if (!response.ok) {
    throw new ApiError(response.status, `Erro ${response.status} em ${path}`);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export type HealthStatus = 'UP' | 'DOWN' | 'OUT_OF_SERVICE' | 'UNKNOWN';

export interface Health {
  status: HealthStatus;
}

/** Status do backend via Spring Boot Actuator. */
export function getHealth(signal?: AbortSignal): Promise<Health> {
  return apiFetch<Health>('/actuator/health', { signal });
}
