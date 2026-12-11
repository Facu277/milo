export interface PasoStepper {
  /** Nombre corto del paso ("Servicio"). */
  nombre: string;
  /** Instrucción que se muestra cuando es el paso actual ("Elegí el servicio"). */
  instruccion: string;
}

/** Pasos del flujo de reserva (MASTER §5): Servicio → Prestador → Día y horario → Pago. */
export const PASOS_RESERVA: PasoStepper[] = [
  { nombre: 'Servicio', instruccion: 'Elegí el servicio' },
  { nombre: 'Prestador', instruccion: 'Elegí quién te atiende' },
  { nombre: 'Día y horario', instruccion: 'Elegí el día y el horario' },
  { nombre: 'Pago', instruccion: 'Pagá para confirmar tu turno' },
];
