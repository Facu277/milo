import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';
import type {
  ActualizarNegocioRequest,
  AgendaFranja,
  AgendaFranjaRequest,
  ClienteCartera,
  ClienteCarteraDetalle,
  Empleado,
  EmpleadoActualizarRequest,
  EmpleadoCrearRequest,
  EstadoTurno,
  MetricasAdmin,
  NegocioConfiguracion,
  Servicio,
  ServicioAsignado,
  ServicioRequest,
  Turno,
  TurnoManualRequest,
} from './types';

function useInvalidar(...claves: string[][]) {
  const qc = useQueryClient();
  return () => {
    claves.forEach((queryKey) => void qc.invalidateQueries({ queryKey }));
  };
}

/**
 * Igual que {@link useInvalidar}, pero la mutación termina recién cuando las listas activas se
 * volvieron a pedir. Se usa al eliminar: el diálogo de confirmación se cierra con la fila ya
 * fuera del DOM y el foco no queda apuntando a un botón que está por desaparecer.
 */
function useInvalidarYEsperar(...claves: string[][]) {
  const qc = useQueryClient();
  return async () => {
    await Promise.all(claves.map((queryKey) => qc.invalidateQueries({ queryKey })));
  };
}

// ------------------------------------------------------------------ negocio

export function useNegocioConfig() {
  return useQuery({
    queryKey: ['admin', 'negocio'],
    queryFn: async () => (await api.get<NegocioConfiguracion>('/admin/negocio')).data,
  });
}

export function useActualizarNegocio() {
  const invalidar = useInvalidar(['admin', 'negocio'], ['admin', 'servicios'], ['publico']);
  return useMutation({
    mutationFn: async (req: ActualizarNegocioRequest) =>
      (await api.put<NegocioConfiguracion>('/admin/negocio', req)).data,
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ servicios

export function useAdminServicios() {
  return useQuery({
    queryKey: ['admin', 'servicios'],
    queryFn: async () => (await api.get<Servicio[]>('/admin/servicios')).data,
  });
}

export function useGuardarServicio() {
  const invalidar = useInvalidar(['admin', 'servicios'], ['admin', 'empleados'], ['publico']);
  return useMutation({
    mutationFn: async (vars: { id?: string; req: ServicioRequest }) =>
      vars.id
        ? (await api.put<Servicio>(`/admin/servicios/${vars.id}`, vars.req)).data
        : (await api.post<Servicio>('/admin/servicios', vars.req)).data,
    onSuccess: invalidar,
  });
}

export function useCambiarActivoServicio() {
  const invalidar = useInvalidar(['admin', 'servicios'], ['admin', 'empleados'], ['publico']);
  return useMutation({
    mutationFn: async (vars: { id: string; activo: boolean }) =>
      (await api.patch<Servicio>(`/admin/servicios/${vars.id}/estado`, { activo: vars.activo })).data,
    onSuccess: invalidar,
  });
}

export function useBajaServicio() {
  const invalidar = useInvalidar(['admin', 'servicios'], ['admin', 'empleados'], ['publico']);
  return useMutation({
    mutationFn: async (id: string) => {
      await api.delete(`/admin/servicios/${id}`);
    },
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ empleados

export function useAdminEmpleados() {
  return useQuery({
    queryKey: ['admin', 'empleados'],
    queryFn: async () => (await api.get<Empleado[]>('/admin/empleados')).data,
  });
}

export function useCrearEmpleado() {
  const invalidar = useInvalidar(['admin', 'empleados']);
  return useMutation({
    mutationFn: async (req: EmpleadoCrearRequest) => (await api.post<Empleado>('/admin/empleados', req)).data,
    onSuccess: invalidar,
  });
}

export function useActualizarEmpleado() {
  const invalidar = useInvalidar(['admin', 'empleados']);
  return useMutation({
    mutationFn: async (vars: { id: string; req: EmpleadoActualizarRequest }) =>
      (await api.put<Empleado>(`/admin/empleados/${vars.id}`, vars.req)).data,
    onSuccess: invalidar,
  });
}

export function useCambiarActivoEmpleado() {
  const invalidar = useInvalidar(['admin', 'empleados'], ['publico']);
  return useMutation({
    mutationFn: async (vars: { id: string; activo: boolean }) =>
      (await api.patch<Empleado>(`/admin/empleados/${vars.id}/estado`, { activo: vars.activo })).data,
    onSuccess: invalidar,
  });
}

/** Habilita o quita la habilitación empleado ↔ servicio (empleado_servicio). */
export function useHabilitacionServicio() {
  const invalidar = useInvalidar(['admin', 'empleados'], ['admin', 'agendas'], ['publico']);
  return useMutation({
    mutationFn: async (vars: { empleadoId: string; servicioId: string; habilitar: boolean }) => {
      const url = `/admin/empleados/${vars.empleadoId}/servicios/${vars.servicioId}`;
      return vars.habilitar
        ? (await api.put<ServicioAsignado[]>(url)).data
        : (await api.delete<ServicioAsignado[]>(url)).data;
    },
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ agendas

export function useAdminAgendas(empleadoId: string | null) {
  return useQuery({
    queryKey: ['admin', 'agendas', empleadoId ?? 'todas'],
    queryFn: async () =>
      (await api.get<AgendaFranja[]>('/admin/agendas', { params: empleadoId ? { empleadoId } : {} })).data,
  });
}

export function useGuardarFranjaAdmin() {
  const invalidar = useInvalidar(['admin', 'agendas'], ['publico']);
  return useMutation({
    mutationFn: async (vars: { id?: string; empleadoId: string; req: AgendaFranjaRequest }) =>
      vars.id
        ? (await api.put<AgendaFranja>(`/admin/agendas/${vars.id}`, vars.req)).data
        : (await api.post<AgendaFranja>('/admin/agendas', vars.req, { params: { empleadoId: vars.empleadoId } }))
            .data,
    onSuccess: invalidar,
  });
}

export function useEliminarFranjaAdmin() {
  const invalidar = useInvalidarYEsperar(['admin', 'agendas'], ['publico']);
  return useMutation({
    mutationFn: async (id: string) => {
      await api.delete(`/admin/agendas/${id}`);
    },
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ turnos

export interface FiltroTurnosAdmin {
  fecha?: string;
  desde?: string;
  hasta?: string;
  empleadoId?: string;
  estado?: EstadoTurno;
}

function limpiar<T extends object>(o: T): Partial<T> {
  return Object.fromEntries(Object.entries(o).filter(([, v]) => v !== undefined && v !== '')) as Partial<T>;
}

export function useAdminTurnos(filtro: FiltroTurnosAdmin) {
  return useQuery({
    queryKey: ['admin', 'turnos', filtro],
    queryFn: async () => (await api.get<Turno[]>('/admin/turnos', { params: limpiar(filtro) })).data,
  });
}

const INVALIDAR_TURNOS = [['admin', 'turnos'], ['admin', 'metricas'], ['admin', 'clientes'], ['publico'], ['notificaciones'], ['empleado']];

export function useCrearTurnoManual() {
  const invalidar = useInvalidar(...INVALIDAR_TURNOS);
  return useMutation({
    mutationFn: async (req: TurnoManualRequest) => (await api.post<Turno>('/admin/turnos', req)).data,
    onSuccess: invalidar,
  });
}

export function useAccionTurnoAdmin() {
  const invalidar = useInvalidar(...INVALIDAR_TURNOS);
  return useMutation({
    mutationFn: async (
      vars:
        | { turnoId: string; accion: 'en-curso' | 'finalizar' }
        | { turnoId: string; accion: 'cancelar'; motivo: string }
        | { turnoId: string; accion: 'reasignar'; empleadoId: string },
    ) => {
      const base = `/admin/turnos/${vars.turnoId}`;
      switch (vars.accion) {
        case 'en-curso':
          return (await api.post<Turno>(`${base}/en-curso`)).data;
        case 'finalizar':
          return (await api.post<Turno>(`${base}/finalizar`)).data;
        case 'cancelar':
          return (await api.post<Turno>(`${base}/cancelar`, { motivo: vars.motivo })).data;
        case 'reasignar':
          return (await api.patch<Turno>(`${base}/empleado`, { empleadoId: vars.empleadoId })).data;
      }
    },
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ cartera

export function useCartera() {
  return useQuery({
    queryKey: ['admin', 'clientes'],
    queryFn: async () => (await api.get<ClienteCartera[]>('/admin/clientes')).data,
  });
}

export function useClienteCartera(clienteId: string | null) {
  return useQuery({
    queryKey: ['admin', 'clientes', clienteId],
    queryFn: async () => (await api.get<ClienteCarteraDetalle>(`/admin/clientes/${clienteId}`)).data,
    enabled: Boolean(clienteId),
  });
}

export function useGuardarNotas() {
  const invalidar = useInvalidar(['admin', 'clientes']);
  return useMutation({
    mutationFn: async (vars: { clienteId: string; notasInternas: string | null }) =>
      (
        await api.patch<ClienteCarteraDetalle>(`/admin/clientes/${vars.clienteId}/notas`, {
          notasInternas: vars.notasInternas,
        })
      ).data,
    onSuccess: invalidar,
  });
}

// ------------------------------------------------------------------ métricas

export function useMetricasAdmin(desde: string, hasta: string) {
  return useQuery({
    queryKey: ['admin', 'metricas', desde, hasta],
    queryFn: async () =>
      (await api.get<MetricasAdmin>('/admin/metricas', { params: limpiar({ desde, hasta }) })).data,
  });
}
