import axios, { AxiosError, AxiosHeaders, type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios';
import { afterEach, describe, expect, it } from 'vitest';
import { sessionStore } from '../auth/session';
import type { AuthResponse } from './types';
import { instalarInterceptores } from './client';
import { ApiError, segundosDeReintento } from './errors';

function login(token: string) {
  const auth: AuthResponse = {
    token,
    tipoToken: 'Bearer',
    expiraEn: new Date(Date.now() + 3_600_000).toISOString(),
    expiraEnSegundos: 3600,
    usuario: { id: 'u1', nombre: 'Juan', email: 'juan@example.com', rol: 'CLIENTE', negocioId: null, negocioNombre: null },
  };
  sessionStore.iniciar(auth);
}

/** Instancia con un adapter falso que responde según la función dada. */
function instancia(responder: (config: InternalAxiosRequestConfig) => { status: number; data?: unknown; headers?: Record<string, string> }) {
  const vistos: InternalAxiosRequestConfig[] = [];
  const adapter: AxiosAdapter = async (config) => {
    vistos.push(config);
    const { status, data = {}, headers = {} } = responder(config);
    const respuesta = { data, status, statusText: String(status), headers: AxiosHeaders.from(headers), config };
    if (status >= 400) {
      throw new AxiosError(`HTTP ${status}`, AxiosError.ERR_BAD_REQUEST, config, null, respuesta);
    }
    return respuesta;
  };
  return { api: instalarInterceptores(axios.create({ adapter })), vistos };
}

const problema = (status: number, codigo: string, detail: string) => ({ type: 'about:blank', title: 'Error', status, detail, codigo });

async function capturar(p: Promise<unknown>): Promise<ApiError> {
  try {
    await p;
  } catch (e) {
    return e as ApiError;
  }
  throw new Error('Se esperaba un error');
}

describe('interceptor de axios', () => {
  afterEach(() => sessionStore.cerrar());

  it('adjunta el JWT de memoria como Bearer', async () => {
    login('abc.def.ghi');
    const { api, vistos } = instancia(() => ({ status: 200 }));
    await api.get('/auth/me');
    expect(AxiosHeaders.from(vistos[0]?.headers).get('Authorization')).toBe('Bearer abc.def.ghi');
  });

  it('no envía Authorization sin sesión', async () => {
    const { api, vistos } = instancia(() => ({ status: 200 }));
    await api.get('/publico/negocios');
    expect(AxiosHeaders.from(vistos[0]?.headers).has('Authorization')).toBe(false);
  });

  it('401 cierra la sesión', async () => {
    login('token-vencido');
    const { api } = instancia(() => ({ status: 401, data: problema(401, 'TOKEN_INVALIDO', 'Tu sesión expiró.') }));
    const error = await capturar(api.get('/clientes/me/turnos'));
    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(401);
    expect(sessionStore.token()).toBeNull();
    expect(sessionStore.motivoUltimoCierre()).toBe('no-autorizado');
  });

  it('un 401 tardío con un token viejo no cierra la sesión nueva', async () => {
    login('viejo');
    const { api } = instancia(() => {
      login('nuevo'); // el email se rectificó mientras el request estaba en vuelo
      return { status: 401, data: problema(401, 'TOKEN_INVALIDO', 'Token inválido.') };
    });
    await capturar(api.get('/clientes/me/turnos'));
    expect(sessionStore.token()).toBe('nuevo');
  });

  it('403 PASSWORD_ACTUAL_INCORRECTA NO cierra la sesión y expone el detail', async () => {
    login('vigente');
    const { api } = instancia(() => ({ status: 403, data: problema(403, 'PASSWORD_ACTUAL_INCORRECTA', 'La contraseña actual no es correcta.') }));
    const error = await capturar(api.patch('/clientes/me/privacidad/rectificar', { email: 'x@y.com' }));
    expect(error.status).toBe(403);
    expect(error.codigo).toBe('PASSWORD_ACTUAL_INCORRECTA');
    expect(error.message).toBe('La contraseña actual no es correcta.');
    expect(sessionStore.token()).toBe('vigente');
  });

  it('muestra el detail del ProblemDetail y los errores por campo', async () => {
    const { api } = instancia(() => ({
      status: 400,
      data: { ...problema(400, 'VALIDACION', 'La solicitud contiene datos inválidos.'), errores: [{ campo: 'dni', mensaje: 'El DNI debe tener 7 u 8 dígitos, sin puntos.' }] },
    }));
    const error = await capturar(api.post('/auth/registro-cliente', {}));
    expect(error.message).toBe('El DNI debe tener 7 u 8 dígitos, sin puntos.');
    expect(error.errorDe('dni')).toBe('El DNI debe tener 7 u 8 dígitos, sin puntos.');
  });

  it('409 LIMITE_RESERVAS_PENDIENTES conserva código y detail', async () => {
    login('cliente');
    const { api } = instancia(() => ({ status: 409, data: problema(409, 'LIMITE_RESERVAS_PENDIENTES', 'Ya tenés 3 reservas pendientes de pago.') }));
    const error = await capturar(api.post('/clientes/me/turnos', {}));
    expect(error.codigo).toBe('LIMITE_RESERVAS_PENDIENTES');
    expect(error.message).toBe('Ya tenés 3 reservas pendientes de pago.');
    expect(sessionStore.token()).toBe('cliente');
  });

  it('429 usa el header Retry-After para el aviso', async () => {
    const { api } = instancia(() => ({
      status: 429,
      headers: { 'Retry-After': '42' },
      data: problema(429, 'DEMASIADOS_INTENTOS', 'Superaste el límite de intentos. Probá de nuevo en 42 segundos.'),
    }));
    const error = await capturar(api.post('/auth/login', {}));
    expect(error.status).toBe(429);
    expect(error.reintentarEnSegundos).toBe(42);
    expect(error.message).toContain('42 segundos');
  });

  it('429 sin Retry-After legible (CORS) cae al número del detail', async () => {
    const { api } = instancia(() => ({ status: 429, data: problema(429, 'DEMASIADOS_INTENTOS', 'Superaste el límite de intentos. Probá de nuevo en 17 segundos.') }));
    const error = await capturar(api.post('/auth/login', {}));
    expect(error.reintentarEnSegundos).toBe(17);
  });

  it('sin respuesta del servidor informa un error de conexión', async () => {
    const adapter: AxiosAdapter = async (config) => {
      throw new AxiosError('Network Error', AxiosError.ERR_NETWORK, config);
    };
    const api = instalarInterceptores(axios.create({ adapter }));
    const error = await capturar(api.get('/publico/negocios'));
    expect(error.codigo).toBe('SIN_CONEXION');
  });
});

describe('segundosDeReintento', () => {
  it('admite Retry-After como fecha HTTP', () => {
    const ahora = Date.parse('2026-12-11T13:00:00Z');
    expect(segundosDeReintento('Fri, 11 Dec 2026 13:01:00 GMT', undefined, ahora)).toBe(60);
  });
  it('devuelve null si no hay dato', () => {
    expect(segundosDeReintento(undefined, 'sin números')).toBeNull();
  });
});
