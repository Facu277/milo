import { useQuery } from '@tanstack/react-query';
import { api } from './client';
import type { Disponibilidad, NegocioPublico, PrestadorPublico, ServicioPublico } from './types';

export const clavesPublico = {
  negocios: ['publico', 'negocios'] as const,
  negocio: (id: string) => ['publico', 'negocios', id] as const,
  servicios: (id: string) => ['publico', 'negocios', id, 'servicios'] as const,
  prestadores: (negocioId: string, servicioId: string) =>
    ['publico', 'negocios', negocioId, 'servicios', servicioId, 'prestadores'] as const,
  disponibilidad: (negocioId: string, servicioId: string, fecha: string, empleadoId: string | null) =>
    ['publico', 'disponibilidad', negocioId, servicioId, fecha, empleadoId ?? 'cualquiera'] as const,
};

export function useNegociosPublicos() {
  return useQuery({
    queryKey: clavesPublico.negocios,
    queryFn: async () => (await api.get<NegocioPublico[]>('/publico/negocios')).data,
  });
}

export function useNegocioPublico(negocioId: string | undefined) {
  return useQuery({
    queryKey: clavesPublico.negocio(negocioId ?? ''),
    queryFn: async () => (await api.get<NegocioPublico>(`/publico/negocios/${negocioId}`)).data,
    enabled: Boolean(negocioId),
  });
}

export function useServiciosPublicos(negocioId: string | undefined) {
  return useQuery({
    queryKey: clavesPublico.servicios(negocioId ?? ''),
    queryFn: async () => (await api.get<ServicioPublico[]>(`/publico/negocios/${negocioId}/servicios`)).data,
    enabled: Boolean(negocioId),
  });
}

export function usePrestadores(negocioId: string | undefined, servicioId: string | null | undefined) {
  return useQuery({
    queryKey: clavesPublico.prestadores(negocioId ?? '', servicioId ?? ''),
    queryFn: async () =>
      (await api.get<PrestadorPublico[]>(`/publico/negocios/${negocioId}/servicios/${servicioId}/empleados`)).data,
    enabled: Boolean(negocioId && servicioId),
  });
}

/** Slots libres reales; se refresca cada 30 s porque otros clientes reservan en paralelo. */
export function useDisponibilidad(
  negocioId: string | undefined,
  servicioId: string | null | undefined,
  fecha: string | null,
  empleadoId: string | null,
) {
  return useQuery({
    queryKey: clavesPublico.disponibilidad(negocioId ?? '', servicioId ?? '', fecha ?? '', empleadoId),
    queryFn: async () =>
      (
        await api.get<Disponibilidad>(`/publico/negocios/${negocioId}/servicios/${servicioId}/disponibilidad`, {
          params: { fecha, ...(empleadoId ? { empleadoId } : {}) },
        })
      ).data,
    enabled: Boolean(negocioId && servicioId && fecha),
    refetchInterval: 30_000,
  });
}
