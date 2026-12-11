import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';
import type { CambioEstadoNegocioRequest, MetricasGlobales, NegocioDetalleOwner, NegocioResumenOwner } from './types';

export function useOwnerNegocios() {
  return useQuery({
    queryKey: ['owner', 'negocios'],
    queryFn: async () => (await api.get<NegocioResumenOwner[]>('/owner/negocios')).data,
  });
}

export function useOwnerNegocio(id: string | undefined) {
  return useQuery({
    queryKey: ['owner', 'negocios', id],
    queryFn: async () => (await api.get<NegocioDetalleOwner>(`/owner/negocios/${id}`)).data,
    enabled: Boolean(id),
  });
}

export function useOwnerMetricas() {
  return useQuery({
    queryKey: ['owner', 'metricas'],
    queryFn: async () => (await api.get<MetricasGlobales>('/owner/metricas')).data,
  });
}

export function useCambiarEstadoNegocio() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (vars: { negocioId: string; req: CambioEstadoNegocioRequest }) =>
      (await api.patch<NegocioDetalleOwner>(`/owner/negocios/${vars.negocioId}/estado`, vars.req)).data,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['owner'] });
      void qc.invalidateQueries({ queryKey: ['publico'] });
    },
  });
}
