import { isAxiosError } from 'axios';

/** Error de validación por campo ({@code errores} del ProblemDetail de VALIDACION). */
export interface ErrorCampo {
  campo: string;
  mensaje: string;
}

/**
 * Error normalizado de la API. El backend responde siempre ProblemDetail (RFC 9457):
 * {@code {type, title, status, detail, codigo, timestamp, errores?}}. En la UI se muestra el
 * {@code detail}; el {@code codigo} es estable y sirve para decidir comportamiento.
 */
export class ApiError extends Error {
  readonly status: number;
  readonly codigo: string;
  readonly titulo: string;
  readonly errores: ErrorCampo[];
  /** Solo en 429: segundos hasta poder reintentar. */
  readonly reintentarEnSegundos: number | null;

  constructor(params: {
    status: number;
    codigo: string;
    titulo: string;
    detalle: string;
    errores?: ErrorCampo[];
    reintentarEnSegundos?: number | null;
  }) {
    super(params.detalle);
    this.name = 'ApiError';
    this.status = params.status;
    this.codigo = params.codigo;
    this.titulo = params.titulo;
    this.errores = params.errores ?? [];
    this.reintentarEnSegundos = params.reintentarEnSegundos ?? null;
  }

  /** Mensaje del primer error del campo indicado (validación 400). */
  errorDe(campo: string): string | undefined {
    return this.errores.find((e) => e.campo === campo || e.campo.endsWith(`.${campo}`))?.mensaje;
  }
}

export const CODIGO_PASSWORD_INCORRECTA = 'PASSWORD_ACTUAL_INCORRECTA';
export const CODIGO_LIMITE_PENDIENTES = 'LIMITE_RESERVAS_PENDIENTES';
export const CODIGO_DEMASIADOS_INTENTOS = 'DEMASIADOS_INTENTOS';
export const CODIGO_TRANSFERENCIA_NO_DISPONIBLE = 'TRANSFERENCIA_NO_DISPONIBLE';
export const CODIGO_BLOQUEO_EXPIRADO = 'BLOQUEO_EXPIRADO';

interface ProblemDetailCrudo {
  title?: unknown;
  detail?: unknown;
  codigo?: unknown;
  errores?: unknown;
}

/**
 * Segundos de espera de un 429. Prioriza el header {@code Retry-After} (RFC 9110: segundos o
 * fecha HTTP); si el navegador no lo expone (CORS), cae al número que trae el {@code detail}.
 */
export function segundosDeReintento(retryAfter: unknown, detalle: string | undefined, ahoraMs = Date.now()): number | null {
  if (typeof retryAfter === 'string' || typeof retryAfter === 'number') {
    const texto = String(retryAfter).trim();
    if (/^\d+$/.test(texto)) {
      return Number(texto);
    }
    const fecha = Date.parse(texto);
    if (!Number.isNaN(fecha)) {
      return Math.max(0, Math.ceil((fecha - ahoraMs) / 1000));
    }
  }
  const enDetalle = detalle?.match(/(\d+)\s*segundo/i);
  return enDetalle?.[1] ? Number(enDetalle[1]) : null;
}

function esErrorCampo(x: unknown): x is ErrorCampo {
  return typeof x === 'object' && x !== null && 'campo' in x && 'mensaje' in x;
}

/** Convierte cualquier error (axios, red, código) en un {@link ApiError}. */
export function aApiError(error: unknown): ApiError {
  if (error instanceof ApiError) {
    return error;
  }
  if (isAxiosError(error)) {
    if (!error.response) {
      return new ApiError({
        status: 0,
        codigo: 'SIN_CONEXION',
        titulo: 'Sin conexión',
        detalle: 'No pudimos conectarnos con el servidor de Milo. Revisá tu conexión e intentá nuevamente.',
      });
    }
    const { status, data, headers } = error.response;
    const pd: ProblemDetailCrudo = typeof data === 'object' && data !== null ? (data as ProblemDetailCrudo) : {};
    const detalleServidor = typeof pd.detail === 'string' ? pd.detail : undefined;
    const errores = Array.isArray(pd.errores) ? pd.errores.filter(esErrorCampo) : [];
    let detalle = detalleServidor ?? mensajePorEstado(status);
    if (errores.length > 0 && pd.codigo === 'VALIDACION') {
      detalle = errores.map((e) => e.mensaje).join(' ');
    }
    let reintentar: number | null = null;
    if (status === 429) {
      const retryAfter: unknown =
        headers && typeof (headers as { get?: unknown }).get === 'function'
          ? (headers as { get: (n: string) => unknown }).get('retry-after')
          : (headers as Record<string, unknown> | undefined)?.['retry-after'];
      reintentar = segundosDeReintento(retryAfter, detalleServidor);
      detalle =
        reintentar !== null
          ? `Superaste el límite de intentos. Esperá ${reintentar} segundos antes de volver a probar.`
          : 'Superaste el límite de intentos. Esperá un momento antes de volver a probar.';
    }
    return new ApiError({
      status,
      codigo: typeof pd.codigo === 'string' ? pd.codigo : `HTTP_${status}`,
      titulo: typeof pd.title === 'string' ? pd.title : 'Error',
      detalle,
      errores,
      reintentarEnSegundos: reintentar,
    });
  }
  if (error instanceof Error) {
    return new ApiError({ status: 0, codigo: 'ERROR_CLIENTE', titulo: 'Error', detalle: error.message });
  }
  return new ApiError({ status: 0, codigo: 'ERROR_CLIENTE', titulo: 'Error', detalle: 'Ocurrió un error inesperado.' });
}

function mensajePorEstado(status: number): string {
  if (status === 401) return 'Tu sesión no es válida o expiró. Iniciá sesión nuevamente.';
  if (status === 403) return 'No tenés permisos para realizar esta operación.';
  if (status === 404) return 'No encontramos lo que buscabas.';
  if (status >= 500) return 'Ocurrió un error en el servidor. Intentá nuevamente más tarde.';
  return 'No pudimos completar la operación.';
}
