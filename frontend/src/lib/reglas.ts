import type { Turno } from '../api/types';
import { BLOQUEO_CHECKOUT_MS, HORAS_POLITICA_REPROGRAMACION, OFFSET_ARGENTINA } from './config';

// ------------------------------------------------------------------ contador de 10:00

/**
 * Milisegundos que le quedan al bloqueo del checkout, calculados SIEMPRE desde
 * {@code bloqueoExpiraEn} del servidor (no es un timer local que se decrementa).
 *
 * @param desfaseMs reloj del cliente menos reloj del servidor (si se conoce): corrige un
 *                  reloj local adelantado o atrasado
 * @returns valor entre 0 y 10 minutos (un reloj local atrasado no muestra más de 10:00)
 */
export function msRestantesBloqueo(bloqueoExpiraEn: string | null | undefined, ahoraMs: number, desfaseMs = 0): number {
  if (!bloqueoExpiraEn) return 0;
  const expira = Date.parse(bloqueoExpiraEn);
  if (Number.isNaN(expira)) return 0;
  const ahoraServidor = ahoraMs - desfaseMs;
  return Math.min(BLOQUEO_CHECKOUT_MS, Math.max(0, expira - ahoraServidor));
}

/** 600000 → "10:00"; redondea hacia arriba para no mostrar "00:00" con tiempo restante. */
export function formatMinSeg(ms: number): string {
  const totalSeg = Math.max(0, Math.ceil(ms / 1000));
  const min = Math.floor(totalSeg / 60);
  const seg = totalSeg % 60;
  return `${String(min).padStart(2, '0')}:${String(seg).padStart(2, '0')}`;
}

/**
 * Desfase entre relojes estimado al crear la reserva: el {@code createdAt} del turno es "ahora"
 * en el servidor. Si el valor es absurdo (más de 1 h) se ignora.
 */
export function estimarDesfaseMs(createdAtServidor: string, recibidoEnMs: number): number {
  const creado = Date.parse(createdAtServidor);
  if (Number.isNaN(creado)) return 0;
  const desfase = recibidoEnMs - creado;
  return Math.abs(desfase) > 60 * 60 * 1000 ? 0 : desfase;
}

const desfasesPorTurno = new Map<string, number>();

export function recordarDesfase(turnoId: string, desfaseMs: number): void {
  desfasesPorTurno.set(turnoId, desfaseMs);
}

export function desfaseDe(turnoId: string): number {
  return desfasesPorTurno.get(turnoId) ?? 0;
}

// ------------------------------------------------------------------ regla de 48 hs

/** Inicio del turno como instante: fecha y hora son hora local del negocio (Argentina, UTC-3). */
export function inicioTurnoMs(fecha: string, horaInicio: string): number {
  const hora = horaInicio.length === 5 ? `${horaInicio}:00` : horaInicio.slice(0, 8);
  return Date.parse(`${fecha}T${hora}${OFFSET_ARGENTINA}`);
}

/** Horas (con decimales) que faltan para el inicio del turno; negativas si ya empezó. */
export function horasHastaTurno(fecha: string, horaInicio: string, ahoraMs: number): number {
  return (inicioTurnoMs(fecha, horaInicio) - ahoraMs) / 3_600_000;
}

/** Política de docs/03 §2: reprogramación gratuita solo si faltan >= 48 hs. */
export function faltanAlMenos48Hs(fecha: string, horaInicio: string, ahoraMs: number): boolean {
  return horasHastaTurno(fecha, horaInicio, ahoraMs) >= HORAS_POLITICA_REPROGRAMACION;
}

export type MotivoNoReprogramable =
  | 'menos-de-48hs'
  | 'estado'
  | null;

/**
 * ¿Mostrar habilitado "Reprogramar"? El backend es la fuente de verdad ({@code reprogramable});
 * la UI además vuelve a evaluar las 48 hs con el reloj actual, así el botón se apaga solo si
 * la pantalla quedó abierta y el turno cruzó el límite. Tras una emergencia del prestador no
 * aplica la regla de 48 hs.
 */
export function evaluarReprogramacion(turno: Pick<Turno, 'estado' | 'fecha' | 'horaInicio' | 'reprogramable' | 'esperandoDecisionCliente'>, ahoraMs: number): {
  habilitado: boolean;
  motivo: MotivoNoReprogramable;
} {
  if (turno.esperandoDecisionCliente) {
    return { habilitado: turno.reprogramable, motivo: turno.reprogramable ? null : 'estado' };
  }
  if (turno.estado !== 'CONFIRMADO') {
    return { habilitado: false, motivo: 'estado' };
  }
  if (!faltanAlMenos48Hs(turno.fecha, turno.horaInicio, ahoraMs)) {
    return { habilitado: false, motivo: 'menos-de-48hs' };
  }
  return { habilitado: turno.reprogramable, motivo: turno.reprogramable ? null : 'menos-de-48hs' };
}

/** Rutas internas válidas para los botones de los emails (evita redirecciones abiertas). */
const RUTA_ACCION_VALIDA = /^\/mis-turnos\/[0-9a-fA-F-]{36}(\/(reprogramar|cancelar|cancelar-con-reembolso))?$/;

export function esRutaDeAccionValida(ruta: string | null | undefined): ruta is string {
  return typeof ruta === 'string' && RUTA_ACCION_VALIDA.test(ruta);
}

/**
 * Aviso inicial del checkout para lectores de pantalla (WCAG 2.2.1: se informa el límite de
 * tiempo al empezar). Solo si quedan más de 5 minutos; si no, ya corresponde el aviso de umbral.
 */
export function avisoInicioCheckout(restanteMs: number): string {
  if (restanteMs <= 5 * 60_000) return '';
  const minutos = Math.ceil(restanteMs / 60_000);
  return `Tenés ${minutos} minutos para completar el pago. Te avisamos cuando queden 5 minutos y 1 minuto.`;
}

/**
 * Aviso para lectores de pantalla: el role="timer" no se anuncia solo (aria-live off implícito),
 * así que una región aparte avisa al cruzar los umbrales de 5 y 1 minuto. El texto cambia solo
 * en esos umbrales, de modo que no se interrumpe al usuario cada segundo.
 */
export function avisoTiempoRestante(restanteMs: number): string {
  if (restanteMs <= 0) return 'Se venció el tiempo para pagar.';
  if (restanteMs <= 60_000) return 'Queda menos de 1 minuto para completar el pago. Si no pagás, el horario se libera.';
  if (restanteMs <= 5 * 60_000) return 'Quedan menos de 5 minutos para completar el pago.';
  return '';
}
