import type { AuthResponse, Usuario } from '../api/types';

/**
 * Sesión del usuario guardada SOLO en memoria (variable de módulo).
 *
 * Por seguridad el JWT nunca se escribe en localStorage, sessionStorage ni cookies: un XSS no
 * puede leerlo de un almacenamiento persistente y la sesión muere al recargar o cerrar la
 * pestaña (hay que volver a iniciar sesión).
 */
export interface Sesion {
  token: string;
  /** Instante de expiración del JWT (ms epoch). */
  expiraEnMs: number;
  usuario: Usuario;
}

/** Por qué terminó la última sesión (para avisarlo en el login). */
export type MotivoCierre = 'manual' | 'expirada' | 'no-autorizado' | 'cuenta-suprimida' | null;

type Listener = () => void;

let sesionActual: Sesion | null = null;
let ultimoMotivoCierre: MotivoCierre = null;
let temporizadorExpiracion: ReturnType<typeof setTimeout> | undefined;
const listeners = new Set<Listener>();

function notificar(): void {
  listeners.forEach((l) => l());
}

function programarExpiracion(expiraEnMs: number): void {
  clearTimeout(temporizadorExpiracion);
  const restante = expiraEnMs - Date.now();
  // setTimeout admite hasta ~24,8 días; el JWT de Milo dura 120 minutos.
  if (restante > 0 && restante < 2_147_483_647) {
    temporizadorExpiracion = setTimeout(() => sessionStore.cerrar('expirada'), restante);
  }
}

export const sessionStore = {
  obtener(): Sesion | null {
    return sesionActual;
  },

  token(): string | null {
    return sesionActual?.token ?? null;
  },

  /** Inicia (o reemplaza, p. ej. tras rectificar el email) la sesión con una respuesta de login. */
  iniciar(auth: AuthResponse): Sesion {
    const expiraEnMs = Date.parse(auth.expiraEn);
    sesionActual = {
      token: auth.token,
      expiraEnMs: Number.isNaN(expiraEnMs) ? Date.now() + auth.expiraEnSegundos * 1000 : expiraEnMs,
      usuario: auth.usuario,
    };
    ultimoMotivoCierre = null;
    programarExpiracion(sesionActual.expiraEnMs);
    notificar();
    return sesionActual;
  },

  cerrar(motivo: Exclude<MotivoCierre, null> = 'manual'): void {
    clearTimeout(temporizadorExpiracion);
    const habiaSesion = sesionActual !== null;
    sesionActual = null;
    if (habiaSesion) {
      ultimoMotivoCierre = motivo;
    }
    notificar();
  },

  /** Motivo del último cierre de sesión (se limpia al iniciar una sesión nueva). */
  motivoUltimoCierre(): MotivoCierre {
    return ultimoMotivoCierre;
  },

  suscribir(listener: Listener): () => void {
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  },
};
