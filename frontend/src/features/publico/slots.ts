/** Valor del selector de prestador que significa "cualquiera disponible". */
export const CUALQUIERA = '';

/** Clave estable de un horario elegido ("*" = cualquiera disponible). */
export function claveSlot(empleadoId: string | null, horaInicio: string): string {
  return `${empleadoId ?? '*'}|${horaInicio}`;
}
