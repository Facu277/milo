import { parsearMontoArs } from '../../lib/format';

/**
 * Validaciones del lado del cliente para los ABM del ADMIN. Replican las restricciones de los
 * DTOs del backend (ServicioRequest, EmpleadoCrearRequest/ActualizarRequest, AgendaFranjaRequest)
 * para avisar antes de enviar; la fuente de verdad sigue siendo el backend.
 */
export type Errores<K extends string> = Partial<Record<K, string>>;

export function hayErrores(errores: Record<string, string | undefined>): boolean {
  return Object.values(errores).some(Boolean);
}

function esEntero(texto: string): boolean {
  return /^-?\d+$/.test(texto.trim());
}

// ------------------------------------------------------------------ servicio

export interface FormServicio {
  nombre: string;
  montoArs: string;
  duracionMinutos: string;
}

export function validarServicio(form: FormServicio, duracionFija: boolean): Errores<'nombre' | 'montoArs' | 'duracionMinutos'> {
  const e: Errores<'nombre' | 'montoArs' | 'duracionMinutos'> = {};
  const nombre = form.nombre.trim();
  if (!nombre) e.nombre = 'El nombre del servicio es obligatorio.';
  else if (nombre.length > 150) e.nombre = 'El nombre no puede superar los 150 caracteres.';

  if (!form.montoArs.trim()) {
    e.montoArs = 'El monto en ARS es obligatorio.';
  } else {
    const monto = parsearMontoArs(form.montoArs);
    if (monto === null) e.montoArs = 'Ingresá un monto válido, por ejemplo 15.000 o 15.000,50.';
    else if (monto <= 0) e.montoArs = 'El monto en ARS debe ser mayor a 0.';
    else if (Math.trunc(monto) >= 1e10 || Math.abs(monto * 100 - Math.round(monto * 100)) > 1e-6) {
      e.montoArs = 'El monto admite hasta 10 enteros y 2 decimales.';
    }
  }

  const duracion = form.duracionMinutos.trim();
  if (!duracion) {
    if (duracionFija) e.duracionMinutos = 'La duración es obligatoria porque tu negocio define la duración por servicio.';
  } else if (!esEntero(duracion)) {
    e.duracionMinutos = 'La duración tiene que ser un número entero de minutos.';
  } else if (Number(duracion) < 1) {
    e.duracionMinutos = 'La duración debe ser mayor a 0 minutos.';
  } else if (Number(duracion) > 720) {
    e.duracionMinutos = 'La duración no puede superar los 720 minutos.';
  }
  return e;
}

// ------------------------------------------------------------------ empleado

export interface FormEmpleado {
  nombreCompleto: string;
  email: string;
  telefono: string;
  password: string;
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const TELEFONO = /^(\+?[0-9 ()-]{6,30})?$/;

export function validarEmpleado(form: FormEmpleado, alta: boolean): Errores<'nombreCompleto' | 'email' | 'telefono' | 'password'> {
  const e: Errores<'nombreCompleto' | 'email' | 'telefono' | 'password'> = {};
  const nombre = form.nombreCompleto.trim();
  if (!nombre) e.nombreCompleto = 'El nombre completo es obligatorio.';
  else if (nombre.length > 150) e.nombreCompleto = 'El nombre completo no puede superar los 150 caracteres.';

  if (!TELEFONO.test(form.telefono.trim())) {
    e.telefono = "El teléfono solo admite dígitos, espacios, guiones, paréntesis y un '+' inicial (6 a 30 caracteres).";
  }

  if (alta) {
    const email = form.email.trim();
    if (!email) e.email = 'El email es obligatorio.';
    else if (!EMAIL.test(email) || email.length > 255) e.email = 'El email no tiene un formato válido.';

    if (!form.password) e.password = 'La contraseña es obligatoria.';
    else if (form.password.length < 8 || form.password.length > 72) e.password = 'La contraseña debe tener entre 8 y 72 caracteres.';
  }
  return e;
}

// ------------------------------------------------------------------ franja de agenda

export interface FormFranja {
  servicioId: string;
  horaInicio: string;
  horaFin: string;
  intervaloMinutos: string;
  duracionPersonalizadaMinutos: string;
}

type CampoFranja = 'servicioId' | 'horaInicio' | 'horaFin' | 'intervaloMinutos' | 'duracionPersonalizadaMinutos';

export function validarFranja(form: FormFranja, flexible: boolean): Errores<CampoFranja> {
  const e: Errores<CampoFranja> = {};
  if (!form.horaInicio) e.horaInicio = 'Indicá la hora de inicio.';
  if (!form.horaFin) e.horaFin = 'Indicá la hora de fin.';
  else if (form.horaInicio && form.horaFin <= form.horaInicio) e.horaFin = 'La hora de fin tiene que ser posterior a la de inicio.';

  const intervalo = form.intervaloMinutos.trim();
  if (intervalo) {
    if (!esEntero(intervalo)) e.intervaloMinutos = 'El intervalo tiene que ser un número entero de minutos.';
    else if (Number(intervalo) < 0) e.intervaloMinutos = 'El intervalo entre turnos no puede ser negativo.';
    else if (Number(intervalo) > 240) e.intervaloMinutos = 'El intervalo entre turnos no puede superar los 240 minutos.';
  }

  if (flexible) {
    if (!form.servicioId) e.servicioId = 'En modo flexible elegí el servicio de la franja.';
    const duracion = form.duracionPersonalizadaMinutos.trim();
    if (!duracion) e.duracionPersonalizadaMinutos = 'En modo flexible indicá cuántos minutos te lleva el servicio.';
    else if (!esEntero(duracion) || Number(duracion) < 1 || Number(duracion) > 720) {
      e.duracionPersonalizadaMinutos = 'La duración personalizada debe estar entre 1 y 720 minutos.';
    }
  }
  return e;
}
