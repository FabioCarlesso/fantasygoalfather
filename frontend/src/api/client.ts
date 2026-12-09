export const API_URL = (import.meta.env.VITE_API_URL ?? 'http://localhost:8080').replace(
  /\/+$/,
  '',
);

export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

/** Faz uma requisição à API e devolve o corpo JSON tipado. Lança ApiError em respostas não-2xx. */
export async function apiFetch<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_URL}${path}`, {
    ...init,
    headers: { Accept: 'application/json', ...init?.headers },
  });
  if (!response.ok) {
    throw new ApiError(response.status, `Erro ${response.status} em ${path}`);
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
