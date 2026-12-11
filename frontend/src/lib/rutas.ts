import type { Turno } from '../api/types';

/** Selector de horarios del portal para el mismo negocio, servicio y día de un turno. */
export function rutaSelectorDe(t: Pick<Turno, 'negocioId' | 'servicioId' | 'fecha'>): string {
  return `/negocios/${t.negocioId}?${new URLSearchParams({ servicio: t.servicioId, fecha: t.fecha }).toString()}`;
}
