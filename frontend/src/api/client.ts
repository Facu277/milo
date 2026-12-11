import axios, { AxiosHeaders, type AxiosInstance, type InternalAxiosRequestConfig } from 'axios';
import { sessionStore } from '../auth/session';
import { API_BASE } from '../lib/config';
import { aApiError } from './errors';

/**
 * Instala los interceptores de Milo sobre una instancia de axios (exportado para testearlo):
 *
 * - Request: adjunta {@code Authorization: Bearer <jwt>} leyendo el token de memoria.
 * - Response: normaliza todo error a {@link ApiError} (ProblemDetail → {@code detail}).
 *   - 401: la sesión ya no es válida → se cierra (solo si el request llevaba el token vigente:
 *     un 401 tardío con un token viejo, p. ej. tras rectificar el email, no tumba la sesión nueva).
 *   - 403 (incluido PASSWORD_ACTUAL_INCORRECTA): NO cierra la sesión; lo resuelve el formulario.
 *   - 429: {@code reintentarEnSegundos} sale de {@code Retry-After} (o del detail).
 */
export function instalarInterceptores(instancia: AxiosInstance): AxiosInstance {
  instancia.interceptors.request.use((config: InternalAxiosRequestConfig) => {
    const token = sessionStore.token();
    if (token) {
      const headers = AxiosHeaders.from(config.headers);
      headers.set('Authorization', `Bearer ${token}`);
      config.headers = headers;
    }
    return config;
  });

  instancia.interceptors.response.use(
    (respuesta) => respuesta,
    (error: unknown) => {
      const apiError = aApiError(error);
      if (apiError.status === 401 && axios.isAxiosError(error)) {
        const enviado = AxiosHeaders.from(error.config?.headers).get('Authorization');
        const tokenEnviado = typeof enviado === 'string' ? enviado.replace(/^Bearer\s+/i, '') : null;
        if (tokenEnviado && tokenEnviado === sessionStore.token()) {
          sessionStore.cerrar('no-autorizado');
        }
      }
      return Promise.reject(apiError);
    },
  );
  return instancia;
}

export const api = instalarInterceptores(
  axios.create({
    baseURL: API_BASE,
    timeout: 20_000,
    headers: { Accept: 'application/json' },
  }),
);
