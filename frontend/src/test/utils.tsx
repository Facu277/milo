import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import type { ReactElement } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { vi } from 'vitest';
import { api } from '../api/client';
import { ApiError, type ErrorCampo } from '../api/errors';
import type { Rol, Usuario } from '../api/types';
import { AuthProvider } from '../auth/AuthProvider';
import { sessionStore } from '../auth/session';

/**
 * Renderiza con React Query, sesión y router en memoria. La vista va dentro de un {@code <main>}
 * como en AppLayout, para que la auditoría de axe evalúe los landmarks igual que en la app
 * ({@code sinMain} cuando el test monta el propio AppLayout).
 */
export function renderConProveedores(ui: ReactElement, { ruta = '/', sinMain = false, estado }: { ruta?: string; sinMain?: boolean; estado?: unknown } = {}) {
  const [pathname = '/', search = ''] = ruta.split('?');
  const entrada = estado === undefined ? ruta : { pathname, search: search ? `?${search}` : '', state: estado };
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <MemoryRouter initialEntries={[entrada]}>
          {sinMain ? ui : <main>{ui}</main>}
        </MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>,
  );
}

/** Abre una sesión en memoria con el rol indicado (cerrarla con {@code sessionStore.cerrar()}). */
export function iniciarSesionComo(rol: Rol, parcial: Partial<Usuario> = {}): Usuario {
  const usuario: Usuario = {
    id: `usuario-${rol.toLowerCase()}`,
    nombre: `Demo ${rol}`,
    email: `${rol.toLowerCase()}@demo.test`,
    rol,
    negocioId: rol === 'ADMIN' || rol === 'EMPLEADO' ? 'negocio-1' : null,
    negocioNombre: rol === 'ADMIN' || rol === 'EMPLEADO' ? 'Estudio Estético Belgrano' : null,
    ...parcial,
  };
  sessionStore.iniciar({
    token: `token-${rol}`,
    tipoToken: 'Bearer',
    expiraEn: new Date(Date.now() + 3_600_000).toISOString(),
    expiraEnSegundos: 3600,
    usuario,
  });
  return usuario;
}

type RespuestaGet = unknown | ((config?: { params?: Record<string, unknown> }) => unknown);

/**
 * Stub de {@code api.get} por URL exacta (sin MSW). Cada valor es el {@code data} de la
 * respuesta, una función que lo calcula a partir de los params, o un {@link ApiError} a rechazar.
 * Una URL no prevista responde 404 para que el test falle de forma visible.
 */
export function stubGet(rutas: Record<string, RespuestaGet>) {
  return vi.spyOn(api, 'get').mockImplementation(((url: string, config?: { params?: Record<string, unknown> }) => {
    if (!(url in rutas)) {
      return Promise.reject(new ApiError({ status: 404, codigo: 'RECURSO_NO_ENCONTRADO', titulo: 'Recurso no encontrado', detalle: `GET no previsto: ${url}` }));
    }
    const r = rutas[url];
    const data = typeof r === 'function' ? (r as (c?: typeof config) => unknown)(config) : r;
    return data instanceof ApiError ? Promise.reject(data) : Promise.resolve({ data });
  }) as typeof api.get);
}

export function errorApi(status: number, codigo: string, detalle: string, errores: ErrorCampo[] = []) {
  const titulo = status === 409 ? 'Conflicto con el estado actual' : status === 422 ? 'Regla de negocio incumplida' : 'Solicitud inválida';
  return new ApiError({ status, codigo, titulo, detalle, errores });
}
