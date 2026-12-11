/** Configuración pública leída de las variables VITE_* (nunca secretos: van al bundle). */
const urlCruda = (import.meta.env.VITE_API_URL as string | undefined)?.trim() || 'http://localhost:8081';

/** Origen del backend sin barra final, p. ej. http://localhost:8081. */
export const API_URL = urlCruda.replace(/\/+$/, '');

/** Base de todos los endpoints REST. */
export const API_BASE = `${API_URL}/api/v1`;

/** Botones de acceso rápido con las cuentas demo (docs/05 §1). */
export const MOSTRAR_LOGIN_DEMO = (import.meta.env.VITE_MOSTRAR_LOGIN_DEMO as string | undefined) !== 'false';

/** Zona horaria de todos los negocios (Argentina no aplica horario de verano desde 2009). */
export const ZONA_HORARIA = 'America/Argentina/Buenos_Aires';
export const OFFSET_ARGENTINA = '-03:00';

/** Reglas de negocio replicadas en la UI (la fuente de verdad sigue siendo el backend). */
export const BLOQUEO_CHECKOUT_MS = 10 * 60 * 1000;
export const HORAS_POLITICA_REPROGRAMACION = 48;
