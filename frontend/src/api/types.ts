/**
 * Tipos de la API REST de Milo, transcriptos de los records de
 * backend/src/main/java/com/milo/dto (el backend es la fuente de verdad).
 *
 * Formatos reales del JSON (Jackson):
 * - UUID → string
 * - LocalDate → "2026-12-14"
 * - LocalTime → "11:00:00" (al enviar se acepta "11:00")
 * - OffsetDateTime → "2026-12-10T09:51:51.913-03:00"; Instant → "...Z"
 * - BigDecimal → número JSON (16500.00)
 */

export type Uuid = string;
export type FechaIso = string;
export type HoraIso = string;
export type InstanteIso = string;
export type Monto = number | string;

export type Rol = 'OWNER' | 'ADMIN' | 'EMPLEADO' | 'CLIENTE';
export type EstadoTurno =
  | 'PENDIENTE_PAGO'
  | 'CONFIRMADO'
  | 'EN_CURSO'
  | 'FINALIZADO'
  | 'REPROGRAMADO'
  | 'CANCELADO';
export const ESTADOS_TURNO: EstadoTurno[] = [
  'PENDIENTE_PAGO',
  'CONFIRMADO',
  'EN_CURSO',
  'FINALIZADO',
  'REPROGRAMADO',
  'CANCELADO',
];
export type EstadoNegocio = 'HABILITADO' | 'DESHABILITADO';
export type MetodoPago = 'MERCADO_PAGO' | 'TRANSFERENCIA';
export type CanceladoPor = 'CLIENTE' | 'EMPLEADO' | 'ADMIN' | 'SISTEMA_EXPIRACION';
export type TipoNotificacion = 'CONFIRMACION_TURNO' | 'RECORDATORIO_48HS' | 'CANCELACION_EMPLEADO';
export type ResultadoPagoSimulado = 'APROBADO' | 'RECHAZADO';

// ---------------------------------------------------------------- auth

export interface Usuario {
  id: Uuid;
  nombre: string;
  email: string;
  rol: Rol;
  negocioId: Uuid | null;
  negocioNombre: string | null;
}

export interface AuthResponse {
  token: string;
  tipoToken: string;
  expiraEn: InstanteIso;
  expiraEnSegundos: number;
  usuario: Usuario;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RegistroClienteRequest {
  nombreCompleto: string;
  email: string;
  telefono: string;
  dni?: string;
  password: string;
  aceptoLey25326: boolean;
}

export interface RegistroNegocioRequest {
  nombre: string;
  rubro: string;
  descripcion?: string;
  direccionLocal: string;
  telefono?: string;
  email?: string;
  cantidadEmpleados?: number;
  duracionDefinidaPorAdmin?: boolean;
  cbu?: string;
  cbuAlias?: string;
  admin: {
    nombreCompleto: string;
    email: string;
    telefono?: string;
    password: string;
  };
  aceptoLey25326: boolean;
}

// ---------------------------------------------------------------- público

export interface NegocioPublico {
  id: Uuid;
  nombre: string;
  rubro: string;
  descripcion: string | null;
  direccionLocal: string;
  telefono: string | null;
  email: string | null;
}

export interface ServicioPublico {
  id: Uuid;
  nombre: string;
  descripcion: string | null;
  especializacion: string | null;
  montoArs: Monto;
  /** null si la duración la define cada empleado (la informa cada slot). */
  duracionMinutos: number | null;
}

export interface PrestadorPublico {
  id: Uuid;
  nombreCompleto: string;
  especializacion: string | null;
}

export interface SlotDisponible {
  empleadoId: Uuid;
  empleadoNombre: string;
  horaInicio: HoraIso;
  horaFin: HoraIso;
  duracionMinutos: number;
}

export interface Disponibilidad {
  negocioId: Uuid;
  servicioId: Uuid;
  servicioNombre: string;
  fecha: FechaIso;
  slots: SlotDisponible[];
}

// ---------------------------------------------------------------- turnos

export interface Turno {
  id: Uuid;
  codigoReserva: string;
  negocioId: Uuid;
  negocioNombre: string;
  servicioId: Uuid;
  servicioNombre: string;
  empleadoId: Uuid;
  empleadoNombre: string;
  /** null para el personal del negocio en checkouts sin pago (cliente enmascarado). */
  clienteId: Uuid | null;
  clienteNombre: string;
  fecha: FechaIso;
  horaInicio: HoraIso;
  horaFin: HoraIso;
  lugar: string;
  estado: EstadoTurno;
  montoArs: Monto;
  metodoPago: MetodoPago | null;
  comprobanteUrl: string | null;
  bloqueoExpiraEn: InstanteIso | null;
  motivoCancelacion: string | null;
  canceladoPor: CanceladoPor | null;
  reembolsado: boolean;
  esperandoDecisionCliente: boolean;
  reprogramable: boolean;
  cancelable: boolean;
  createdAt: InstanteIso;
}

export interface ReservaRequest {
  negocioId: Uuid;
  servicioId: Uuid;
  empleadoId: Uuid | null;
  fecha: FechaIso;
  horaInicio: HoraIso;
}

export interface ReprogramacionRequest {
  fecha: FechaIso;
  horaInicio: HoraIso;
  empleadoId: Uuid | null;
}

export interface TurnoManualRequest {
  clienteId: Uuid;
  servicioId: Uuid;
  empleadoId: Uuid | null;
  fecha: FechaIso;
  horaInicio: HoraIso;
  metodoPago: MetodoPago;
}

// ---------------------------------------------------------------- pagos

export interface PagoResponse {
  resultado: ResultadoPagoSimulado;
  mensaje: string;
  turno: Turno;
}

/**
 * Datos bancarios para pagar por transferencia un turno PENDIENTE_PAGO con bloqueo vigente
 * ({@code GET /pagos/transferencia/datos/{turnoId}}, solo el CLIENTE titular). El CBU de un
 * titular persona física es un dato personal (Ley 25.326): vive solo en la caché de React
 * Query, nunca se loguea ni se guarda en localStorage/sessionStorage.
 */
export interface DatosTransferencia {
  turnoId: Uuid;
  codigoReserva: string;
  negocioNombre: string;
  /** CBU de 22 dígitos, o null si el negocio solo informó alias. */
  cbu: string | null;
  /** Alias de transferencia, o null si el negocio solo informó CBU. */
  cbuAlias: string | null;
  montoArs: Monto;
  bloqueoExpiraEn: InstanteIso;
}

// ---------------------------------------------------------------- notificaciones

export type TipoAccion =
  | 'VER_TURNO'
  | 'REPROGRAMAR_TURNO'
  | 'CANCELAR_TURNO'
  | 'REPROGRAMAR_SIN_CARGO'
  | 'CANCELAR_CON_REEMBOLSO';

export interface AccionNotificacion {
  tipo: TipoAccion | string;
  etiqueta: string;
  turnoId: Uuid | null;
  ruta: string;
  metodoHttp: string | null;
  endpoint: string | null;
  advertencia: string | null;
}

export interface Notificacion {
  id: Uuid;
  negocioId: Uuid;
  negocioNombre: string;
  turnoId: Uuid | null;
  codigoReserva: string | null;
  destinatarioEmail: string;
  tipoEvento: TipoNotificacion;
  asunto: string;
  /** null en la vista de auditoría del OWNER. */
  cuerpoHtml: string | null;
  acciones: AccionNotificacion[];
  enviadoAt: InstanteIso;
}

export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamanio: number;
  totalElementos: number;
  totalPaginas: number;
}

export interface RecordatorioSimulacion {
  ventanaDesde: InstanteIso | null;
  ventanaHasta: InstanteIso | null;
  candidatos: number;
  enviados: number;
  omitidos: number;
  turnosNotificados: Uuid[];
}

// ---------------------------------------------------------------- privacidad (ARCO)

export interface DatosPersonales {
  id: Uuid;
  nombreCompleto: string;
  email: string;
  telefono: string;
  dni: string | null;
  aceptoLey25326: boolean;
  fechaConsentimiento: InstanteIso;
  fechaAlta: InstanteIso;
}

export interface VinculoNegocio {
  negocioId: Uuid;
  negocioNombre: string;
  primerTurnoAt: InstanteIso;
  notasInternas: string | null;
}

export interface ExportacionDatos {
  generadoEn: InstanteIso;
  marcoLegal: string;
  titular: DatosPersonales;
  negociosVinculados: VinculoNegocio[];
  turnos: Turno[];
  notificaciones: Notificacion[];
  aclaraciones: string[];
}

export interface RectificacionRequest {
  nombreCompleto?: string;
  telefono?: string;
  email?: string;
  /** "" quita el DNI informado. */
  dni?: string;
  passwordActual?: string;
}

export interface RectificacionResponse {
  datos: DatosPersonales;
  camposModificados: string[];
  emailModificado: boolean;
  nuevaSesion: AuthResponse | null;
}

export interface SupresionRequest {
  confirmo: true;
  passwordActual: string;
}

export interface SupresionResponse {
  suprimidoEn: InstanteIso;
  turnosConservados: number;
  checkoutsCancelados: number;
  notificacionesDisociadas: number;
  vinculosConservados: number;
  mensaje: string;
}

// ---------------------------------------------------------------- owner

export interface NegocioResumenOwner {
  id: Uuid;
  nombre: string;
  rubro: string;
  estado: EstadoNegocio;
  motivoSuspension: string | null;
  createdAt: InstanteIso;
  cantidadEmpleadosDeclarada: number;
  usuariosRegistrados: number;
  serviciosActivos: number;
  serviciosTotales: number;
  turnosTotales: number;
  turnosPorEstado: Partial<Record<EstadoTurno, number>>;
}

export interface NegocioDetalleOwner {
  id: Uuid;
  nombre: string;
  rubro: string;
  descripcion: string | null;
  direccionLocal: string;
  telefono: string | null;
  email: string | null;
  estado: EstadoNegocio;
  motivoSuspension: string | null;
  cantidadEmpleados: number;
  duracionDefinidaPorAdmin: boolean;
  cobroConfigurado: boolean;
  fechaConsentimiento: InstanteIso;
  createdAt: InstanteIso;
  empleados: {
    id: Uuid;
    nombreCompleto: string;
    email: string;
    rol: Rol;
    especializacion: string | null;
    activo: boolean;
  }[];
  servicios: {
    id: Uuid;
    nombre: string;
    especializacion: string | null;
    montoArs: Monto;
    duracionMinutos: number | null;
    activo: boolean;
  }[];
  volumen: {
    turnosPorEstado: Partial<Record<EstadoTurno, number>>;
    turnosTotales: number;
    facturacionBrutaArs: Monto;
    clientesEnCartera: number;
  };
}

export interface CambioEstadoNegocioRequest {
  estado: EstadoNegocio;
  motivo?: string;
}

export interface MetricasGlobales {
  negocios: { total: number; habilitados: number; deshabilitados: number };
  turnosPorEstado: Partial<Record<EstadoTurno, number>>;
  turnosProcesados: number;
  facturacionBrutaArs: Monto;
  rankingNegocios: {
    posicion: number;
    negocioId: Uuid;
    nombre: string;
    estado: EstadoNegocio;
    turnosProcesados: number;
    facturacionBrutaArs: Monto;
  }[];
  usuariosNegocio: { total: number; activos: number };
  clientesRegistrados: number;
  notificacionesSimuladas: number;
  generadoEn: InstanteIso;
}

// ---------------------------------------------------------------- admin

export interface NegocioConfiguracion {
  id: Uuid;
  nombre: string;
  rubro: string;
  descripcion: string | null;
  direccionLocal: string;
  telefono: string | null;
  email: string | null;
  cantidadEmpleados: number;
  duracionDefinidaPorAdmin: boolean;
  estado: EstadoNegocio;
  cbu: string | null;
  cbuAlias: string | null;
  mpPublicKey: string | null;
  aceptoLey25326: boolean;
  fechaConsentimiento: InstanteIso;
  createdAt: InstanteIso;
}

export interface ActualizarNegocioRequest {
  descripcion: string | null;
  direccionLocal: string;
  telefono: string | null;
  email: string | null;
  cantidadEmpleados: number;
  cbu: string | null;
  cbuAlias: string | null;
  mpPublicKey: string | null;
  duracionDefinidaPorAdmin: boolean;
}

export interface Servicio {
  id: Uuid;
  nombre: string;
  descripcion: string | null;
  especializacion: string | null;
  montoArs: Monto;
  duracionMinutos: number | null;
  activo: boolean;
}

export interface ServicioRequest {
  nombre: string;
  descripcion: string | null;
  especializacion: string | null;
  montoArs: number;
  duracionMinutos: number | null;
}

export interface ServicioAsignado {
  servicioId: Uuid;
  nombre: string;
  duracionMinutos: number | null;
  activo: boolean;
}

export interface Empleado {
  id: Uuid;
  nombreCompleto: string;
  email: string;
  telefono: string | null;
  rol: Rol;
  especializacion: string | null;
  activo: boolean;
  servicios: ServicioAsignado[];
}

export interface EmpleadoCrearRequest {
  nombreCompleto: string;
  email: string;
  telefono: string | null;
  password: string;
  rol: 'ADMIN' | 'EMPLEADO';
  especializacion: string | null;
}

export interface EmpleadoActualizarRequest {
  nombreCompleto: string;
  telefono: string | null;
  rol: 'ADMIN' | 'EMPLEADO';
  especializacion: string | null;
}

export interface AgendaFranja {
  id: Uuid;
  empleadoId: Uuid;
  empleadoNombre: string;
  servicioId: Uuid | null;
  servicioNombre: string | null;
  diaSemana: number;
  horaInicio: HoraIso;
  horaFin: HoraIso;
  intervaloMinutos: number;
  duracionPersonalizadaMinutos: number | null;
  duracionEfectivaMinutos: number | null;
}

export interface AgendaFranjaRequest {
  servicioId: Uuid | null;
  diaSemana: number;
  horaInicio: HoraIso;
  horaFin: HoraIso;
  intervaloMinutos: number;
  duracionPersonalizadaMinutos: number | null;
}

export interface ClienteCartera {
  clienteId: Uuid;
  nombreCompleto: string;
  email: string | null;
  telefono: string | null;
  anonimizado: boolean;
  primerTurnoAt: InstanteIso;
  totalTurnos: number;
  ultimoTurno: FechaIso | null;
  notasInternas: string | null;
}

export interface ClienteCarteraDetalle {
  cliente: ClienteCartera;
  historial: {
    turnoId: Uuid;
    codigoReserva: string;
    fecha: FechaIso;
    horaInicio: HoraIso;
    horaFin: HoraIso;
    servicioId: Uuid;
    servicioNombre: string;
    empleadoId: Uuid;
    empleadoNombre: string;
    estado: EstadoTurno;
    montoArs: Monto;
    metodoPago: MetodoPago | null;
    canceladoPor: CanceladoPor | null;
    motivoCancelacion: string | null;
    reembolsado: boolean;
  }[];
}

export interface MontoPorPeriodo {
  periodo: FechaIso;
  total: Monto;
  cantidad: number;
}

export interface MetricasAdmin {
  negocioId: Uuid;
  desde: FechaIso;
  hasta: FechaIso;
  generadoEn: InstanteIso;
  economica: {
    facturacionTotal: Monto;
    facturacionPeriodoAnterior: Monto;
    variacionPorcentual: Monto | null;
    reservasFacturables: number;
    ticketPromedio: Monto | null;
    porDia: MontoPorPeriodo[];
    porSemana: MontoPorPeriodo[];
    porMes: MontoPorPeriodo[];
    porServicio: { servicioId: Uuid; servicioNombre: string; total: Monto; cantidad: number }[];
    porEmpleado: { empleadoId: Uuid; empleadoNombre: string; total: Monto; cantidad: number }[];
    porMedioDePago: Partial<Record<MetodoPago, { total: Monto; cantidad: number }>>;
    balanceCancelaciones: {
      retenidoPorCancelacionesCliente: Monto;
      cantidadRetenidas: number;
      reembolsadoPorEmergencias: Monto;
      cantidadReembolsadas: number;
      balanceNeto: Monto;
    };
  };
  operativa: {
    totalTurnos: number;
    porEstado: Partial<Record<EstadoTurno, { cantidad: number; porcentaje: Monto | null }>>;
    tasaCancelacion: Monto | null;
    tasaReprogramacion: Monto | null;
    esperandoDecisionCliente: number;
    rankingMotivosCancelacion: { canceladoPor: CanceladoPor; motivo: string; cantidad: number }[];
    ocupacionPorEmpleado: {
      empleadoId: Uuid;
      empleadoNombre: string;
      minutosReservados: number;
      minutosDisponibles: number;
      tasaOcupacion: Monto | null;
    }[];
    demandaPorHora: { hora: number; cantidad: number }[];
    demandaPorDiaSemana: { dia: string; cantidad: number }[];
  };
  clientes: {
    clientesAtendidos: number;
    nuevos: number;
    recurrentes: number;
    clientesEnCartera: number;
    clientesRetenidos: number;
    tasaRetencion: Monto | null;
    topPorFrecuencia: TopCliente[];
    topPorGasto: TopCliente[];
  };
}

export interface TopCliente {
  clienteId: Uuid;
  nombre: string;
  turnos: number;
  gastoTotal: Monto;
}
