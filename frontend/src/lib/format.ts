import type { Monto } from '../api/types';
import { OFFSET_ARGENTINA, ZONA_HORARIA } from './config';

const formatoArs = new Intl.NumberFormat('es-AR', { style: 'currency', currency: 'ARS' });

/**
 * Monto en pesos argentinos: {@code 15000 → "$ 15.000,00"}. Intl separa el signo con un
 * espacio no separable (U+00A0) para que "$" y el número no queden en líneas distintas.
 */
export function formatARS(monto: Monto | null | undefined): string {
  if (monto === null || monto === undefined || monto === '') {
    return '—';
  }
  const n = typeof monto === 'number' ? monto : Number(monto);
  return Number.isFinite(n) ? formatoArs.format(n) : '—';
}

/**
 * Monto para pegar en el campo "importe" de una app bancaria: sin "$" ni separador de miles y
 * con coma decimal ({@code 15000 → "15000,00"}). Cadena vacía si el valor no es válido.
 */
export function montoParaTransferir(monto: Monto | null | undefined): string {
  if (monto === null || monto === undefined || monto === '') return '';
  const n = typeof monto === 'number' ? monto : Number(monto);
  return Number.isFinite(n) ? n.toFixed(2).replace('.', ',') : '';
}

/**
 * Monto tipeado por una persona en formato argentino → número, o {@code null} si no es válido.
 * El punto es separador de miles y la coma, decimal: {@code "15.000" → 15000},
 * {@code "15.000,50" → 15000.5}, {@code "1500,5" → 1500.5}. Por compatibilidad se acepta el
 * punto como decimal cuando no puede ser de miles ({@code "15000.50" → 15000.5}).
 */
export function parsearMontoArs(texto: string): number | null {
  const limpio = texto.trim().replace(/^\$\s*/, '').replace(/\s/g, '');
  if (!limpio) return null;
  let normalizado: string;
  if (limpio.includes(',')) {
    if (!/^\d{1,3}(\.\d{3})*(,\d+)?$|^\d+(,\d+)?$/.test(limpio)) return null;
    normalizado = limpio.replace(/\./g, '').replace(',', '.');
  } else if (/^\d{1,3}(\.\d{3})+$/.test(limpio)) {
    normalizado = limpio.replace(/\./g, '');
  } else if (/^\d+(\.\d+)?$/.test(limpio)) {
    normalizado = limpio;
  } else {
    return null;
  }
  const n = Number(normalizado);
  return Number.isFinite(n) ? n : null;
}

/** "11:00:00" → "11:00". */
export function formatHora(hora: string | null | undefined): string {
  return hora ? hora.slice(0, 5) : '—';
}

/** Mediodía en Argentina de una fecha ISO: evita corrimientos de día al formatear. */
function fechaComoInstante(fecha: string): Date {
  return new Date(`${fecha}T12:00:00${OFFSET_ARGENTINA}`);
}

const formatoFechaLarga = new Intl.DateTimeFormat('es-AR', {
  timeZone: ZONA_HORARIA,
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  year: 'numeric',
});
const formatoFechaCorta = new Intl.DateTimeFormat('es-AR', {
  timeZone: ZONA_HORARIA,
  weekday: 'short',
  day: '2-digit',
  month: '2-digit',
});
const formatoFechaHora = new Intl.DateTimeFormat('es-AR', {
  timeZone: ZONA_HORARIA,
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

/** Primera letra en mayúscula (la clase CSS capitalize pondría "De Diciembre De"). */
export function capitalizar(texto: string): string {
  return texto ? texto.charAt(0).toLocaleUpperCase('es-AR') + texto.slice(1) : texto;
}

/** "2026-12-14" → "lunes, 14 de diciembre de 2026" (usar capitalizar() al inicio de un renglón). */
export function formatFechaLarga(fecha: string | null | undefined): string {
  return fecha ? formatoFechaLarga.format(fechaComoInstante(fecha)) : '—';
}

/** "2026-12-14" → "Lun 14/12". */
export function formatFechaCorta(fecha: string | null | undefined): string {
  return fecha ? capitalizar(formatoFechaCorta.format(fechaComoInstante(fecha)).replace(',', '')) : '—';
}

/** Instante ISO (OffsetDateTime / Instant) → "10/12/2026, 09:51" en hora argentina. */
export function formatFechaHora(instante: string | null | undefined): string {
  if (!instante) return '—';
  const d = new Date(instante);
  return Number.isNaN(d.getTime()) ? '—' : formatoFechaHora.format(d);
}

/** Fecha de hoy en Argentina como "yyyy-MM-dd". */
export function hoyArgentina(ahora: Date = new Date()): string {
  // en-CA formatea como yyyy-MM-dd.
  return new Intl.DateTimeFormat('en-CA', {
    timeZone: ZONA_HORARIA,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(ahora);
}

/** Suma días a una fecha ISO "yyyy-MM-dd" (aritmética de calendario, sin husos). */
export function sumarDias(fecha: string, dias: number): string {
  const [a, m, d] = fecha.split('-').map(Number);
  const utc = new Date(Date.UTC(a ?? 1970, (m ?? 1) - 1, (d ?? 1) + dias));
  return utc.toISOString().slice(0, 10);
}

/** Porcentaje del backend (0–100, puede venir null). */
export function formatPorcentaje(valor: Monto | null | undefined): string {
  if (valor === null || valor === undefined) return '—';
  const n = Number(valor);
  return Number.isFinite(n)
    ? `${new Intl.NumberFormat('es-AR', { maximumFractionDigits: 2 }).format(n)} %`
    : '—';
}

export const DIAS_SEMANA = ['', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'] as const;

const DAY_OF_WEEK: Record<string, string> = {
  MONDAY: 'Lunes',
  TUESDAY: 'Martes',
  WEDNESDAY: 'Miércoles',
  THURSDAY: 'Jueves',
  FRIDAY: 'Viernes',
  SATURDAY: 'Sábado',
  SUNDAY: 'Domingo',
};

/** java.time.DayOfWeek ("MONDAY") → "Lunes". */
export function nombreDia(dia: string): string {
  return DAY_OF_WEEK[dia] ?? dia;
}

export const ETIQUETA_ESTADO: Record<string, string> = {
  PENDIENTE_PAGO: 'Pendiente de pago',
  CONFIRMADO: 'Confirmado',
  EN_CURSO: 'En curso',
  FINALIZADO: 'Finalizado',
  REPROGRAMADO: 'Reprogramado',
  CANCELADO: 'Cancelado',
};

export const ETIQUETA_METODO_PAGO: Record<string, string> = {
  MERCADO_PAGO: 'Mercado Pago',
  TRANSFERENCIA: 'Transferencia bancaria',
};

export const ETIQUETA_CANCELADO_POR: Record<string, string> = {
  CLIENTE: 'el cliente',
  EMPLEADO: 'el prestador',
  ADMIN: 'el negocio',
  SISTEMA_EXPIRACION: 'el sistema (venció el plazo de pago)',
};
