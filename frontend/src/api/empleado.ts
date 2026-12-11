import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';
import type { AgendaFranja, AgendaFranjaRequest, EstadoTurno, ServicioAsignado, Turno } from './types';

export function useMisServiciosPrestador() {
  return useQuery({
    queryKey: ['empleado', 'servicios'],
    queryFn: async () => (await api.get<ServicioAsignado[]>('/empleado/servicios')).data,
  });
}

export function useMiAgenda() {
  return useQuery({
    queryKey: ['empleado', 'agenda'],
    queryFn: async () => (await api.get<AgendaFranja[]>('/empleado/agenda')).data,
  });
}

export function useGuardarMiFranja() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (vars: { id?: string; req: AgendaFranjaRequest }) =>
      vars.id
        ? (await api.put<AgendaFranja>(`/empleado/agenda/${vars.id}`, vars.req)).data
        : (await api.post<AgendaFranja>('/empleado/agenda', vars.req)).data,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['empleado', 'agenda'] });
      void qc.invalidateQueries({ queryKey: ['admin', 'agendas'] });
    },
  });
}

export function useEliminarMiFranja() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      await api.delete(`/empleado/agenda/${id}`);
    },
    // Se espera la nueva lista: el diálogo de confirmación se cierra con la franja ya fuera del DOM.
    onSuccess: async () => {
      await Promise.all([qc.invalidateQueries({ queryKey: ['empleado', 'agenda'] }), qc.invalidateQueries({ queryKey: ['admin', 'agendas'] })]);
    },
  });
}

export function useMisTurnosPrestador(filtro: { desde?: string; hasta?: string; estado?: EstadoTurno | '' }) {
  return useQuery({
    queryKey: ['empleado', 'turnos', filtro],
    queryFn: async () =>
      (
        await api.get<Turno[]>('/empleado/turnos', {
          params: Object.fromEntries(Object.entries(filtro).filter(([, v]) => v)),
        })
      ).data,
  });
}

export function useAccionTurnoPrestador() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (
      vars:
        | { turnoId: string; accion: 'en-curso' | 'finalizar' }
        | { turnoId: string; accion: 'cancelar-emergencia'; motivo: string },
    ) => {
      const base = `/empleado/turnos/${vars.turnoId}`;
      if (vars.accion === 'cancelar-emergencia') {
        return (await api.post<Turno>(`${base}/cancelar-emergencia`, { motivo: vars.motivo })).data;
      }
      return (await api.post<Turno>(`${base}/${vars.accion}`)).data;
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['empleado', 'turnos'] });
      void qc.invalidateQueries({ queryKey: ['admin'] });
    },
  });
}
