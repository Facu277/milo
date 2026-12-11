import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { estimarDesfaseMs, recordarDesfase } from '../lib/reglas';
import { api } from './client';
import type {
  DatosTransferencia,
  ExportacionDatos,
  PagoResponse,
  RectificacionRequest,
  RectificacionResponse,
  ReprogramacionRequest,
  ReservaRequest,
  ResultadoPagoSimulado,
  SupresionRequest,
  SupresionResponse,
  Turno,
} from './types';

const BASE = '/clientes/me/turnos';

export const clavesCliente = {
  turnos: ['cliente', 'turnos'] as const,
  turno: (id: string) => ['cliente', 'turnos', id] as const,
  exportacion: ['cliente', 'privacidad', 'exportar'] as const,
  datosTransferencia: (turnoId: string) => ['cliente', 'pagos', 'transferencia', turnoId] as const,
};

export function useMisTurnos() {
  return useQuery({
    queryKey: clavesCliente.turnos,
    queryFn: async () => (await api.get<Turno[]>(BASE)).data,
  });
}

export function useMiTurno(turnoId: string | undefined, opciones?: { refetchInterval?: number | false }) {
  return useQuery({
    queryKey: clavesCliente.turno(turnoId ?? ''),
    queryFn: async () => (await api.get<Turno>(`${BASE}/${turnoId}`)).data,
    enabled: Boolean(turnoId),
    refetchInterval: opciones?.refetchInterval,
  });
}

function useInvalidarTurnos() {
  const qc = useQueryClient();
  return (turno?: Turno) => {
    if (turno) {
      qc.setQueryData(clavesCliente.turno(turno.id), turno);
      // Pagado o no, el checkout terminó: los datos bancarios ya no hacen falta en memoria.
      if (turno.estado !== 'PENDIENTE_PAGO') qc.removeQueries({ queryKey: clavesCliente.datosTransferencia(turno.id) });
    }
    void qc.invalidateQueries({ queryKey: clavesCliente.turnos });
    void qc.invalidateQueries({ queryKey: ['publico', 'disponibilidad'] });
    void qc.invalidateQueries({ queryKey: ['notificaciones'] });
  };
}

/** Inicia el checkout (PENDIENTE_PAGO + bloqueo de 10 min). */
export function useReservar() {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async (req: ReservaRequest) => {
      const turno = (await api.post<Turno>(BASE, req)).data;
      // createdAt ≈ "ahora" del servidor: corrige el contador si el reloj local está corrido.
      recordarDesfase(turno.id, estimarDesfaseMs(turno.createdAt, Date.now()));
      return turno;
    },
    onSuccess: invalidar,
  });
}

export function useReprogramar(turnoId: string) {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async (req: ReprogramacionRequest) =>
      (await api.post<Turno>(`${BASE}/${turnoId}/reprogramar`, req)).data,
    onSuccess: (nuevo) => {
      invalidar(nuevo);
      invalidar();
    },
  });
}

/** Cancelación definitiva sin devolución: exige aceptar la advertencia. */
export function useCancelarTurno(turnoId: string) {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async (aceptoNoReembolso: boolean) =>
      (await api.post<Turno>(`${BASE}/${turnoId}/cancelar`, { aceptoNoReembolso })).data,
    onSuccess: invalidar,
  });
}

/**
 * "Cancelar reserva" desde el checkout, antes de pagar: el turno PENDIENTE_PAGO pasa a CANCELADO
 * y el horario se libera al instante (sin esperar los 10 min del bloqueo). No requiere aceptar
 * la no devolución porque no hubo pago.
 */
export function useCancelarCheckout(turnoId: string) {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async () => (await api.post<Turno>(`${BASE}/${turnoId}/cancelar`)).data,
    onSuccess: invalidar,
  });
}

/** Tras la emergencia del prestador: cancelar con reembolso del 100 %. */
export function useCancelarConReembolso(turnoId: string) {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async () => (await api.post<Turno>(`${BASE}/${turnoId}/cancelar-con-reembolso`)).data,
    onSuccess: invalidar,
  });
}

export function usePagoMercadoPago() {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async (vars: { turnoId: string; resultado: ResultadoPagoSimulado }) =>
      (await api.post<PagoResponse>('/pagos/mercadopago/simular', vars)).data,
    onSuccess: (r) => invalidar(r.turno),
  });
}

/** Tiempo que los datos bancarios quedan en caché sin nadie que los use (dato personal). */
const GC_DATOS_TRANSFERENCIA_MS = 30_000;

/**
 * CBU, alias, monto y referencia para pagar por transferencia (solo el CLIENTE titular de un
 * turno PENDIENTE_PAGO con bloqueo vigente). El CBU puede ser un dato personal (Ley 25.326):
 * vive solo en la caché de React Query con un gcTime corto, nunca en storage ni en logs.
 *
 * Errores relevantes ({@code codigo}): 409 TRANSFERENCIA_NO_DISPONIBLE (el negocio no informó
 * CBU ni alias: solo Mercado Pago), 422 BLOQUEO_EXPIRADO / TURNO_NO_PENDIENTE_PAGO /
 * NEGOCIO_NO_DISPONIBLE y 404 si el turno no es del cliente.
 */
export function useDatosTransferencia(turnoId: string | undefined, habilitado: boolean) {
  return useQuery({
    queryKey: clavesCliente.datosTransferencia(turnoId ?? ''),
    queryFn: async () =>
      (await api.get<DatosTransferencia>(`/pagos/transferencia/datos/${encodeURIComponent(turnoId ?? '')}`)).data,
    enabled: habilitado && Boolean(turnoId),
    gcTime: GC_DATOS_TRANSFERENCIA_MS,
    retry: false,
  });
}

/** Comprobante de transferencia (multipart: el backend solo guarda el nombre del archivo). */
export function useComprobanteTransferencia() {
  const invalidar = useInvalidarTurnos();
  return useMutation({
    mutationFn: async (vars: { turnoId: string; archivo: File }) => {
      const form = new FormData();
      form.append('turnoId', vars.turnoId);
      form.append('archivo', vars.archivo);
      return (await api.post<PagoResponse>('/pagos/transferencia/comprobante', form)).data;
    },
    onSuccess: (r) => invalidar(r.turno),
  });
}

// ------------------------------------------------------------------ privacidad ARCO

const PRIVACIDAD = '/clientes/me/privacidad';

export function useExportarDatos(habilitado: boolean) {
  return useQuery({
    queryKey: clavesCliente.exportacion,
    queryFn: async () => (await api.get<ExportacionDatos>(`${PRIVACIDAD}/exportar`)).data,
    enabled: habilitado,
  });
}

export function useRectificar() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (req: RectificacionRequest) =>
      (await api.patch<RectificacionResponse>(`${PRIVACIDAD}/rectificar`, req)).data,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: clavesCliente.exportacion });
    },
  });
}

export function useSuprimir() {
  return useMutation({
    mutationFn: async (req: SupresionRequest) =>
      (await api.delete<SupresionResponse>(`${PRIVACIDAD}/suprimir`, { data: req })).data,
  });
}
