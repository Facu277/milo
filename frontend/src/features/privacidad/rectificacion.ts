import type { DatosPersonales, RectificacionRequest } from '../../api/types';

/** Solo se envían los campos que cambiaron; DNI vacío ("") quita el DNI informado. */
export function armarRectificacion(
  titular: Pick<DatosPersonales, 'nombreCompleto' | 'telefono' | 'email' | 'dni'>,
  form: { nombreCompleto: string; telefono: string; email: string; dni: string; passwordActual: string },
): RectificacionRequest {
  const req: RectificacionRequest = {};
  if (form.nombreCompleto.trim() !== titular.nombreCompleto) req.nombreCompleto = form.nombreCompleto.trim();
  if (form.telefono.trim() !== titular.telefono) req.telefono = form.telefono.trim();
  const emailNuevo = form.email.trim().toLowerCase();
  if (emailNuevo !== titular.email.toLowerCase()) {
    req.email = emailNuevo;
    req.passwordActual = form.passwordActual;
  }
  if (form.dni.trim() !== (titular.dni ?? '')) req.dni = form.dni.trim();
  return req;
}
