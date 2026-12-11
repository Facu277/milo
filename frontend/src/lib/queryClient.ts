import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/errors';

/** Sin reintentos para errores 4xx (son definitivos: validación, permisos, 429...). */
export function crearQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 15_000,
        retry: (intentos, error) => {
          if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
          return intentos < 1;
        },
      },
      mutations: { retry: false },
    },
  });
}
