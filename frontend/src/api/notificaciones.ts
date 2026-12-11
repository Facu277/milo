import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from './client';
import type { Notificacion, Pagina, RecordatorioSimulacion } from './types';

export function useNotificaciones(pagina: number, tamanio = 20) {
  return useQuery({
    queryKey: ['notificaciones', pagina, tamanio],
    queryFn: async () =>
      (await api.get<Pagina<Notificacion>>('/notificaciones-simuladas', { params: { pagina, tamanio } })).data,
    placeholderData: (previo) => previo,
  });
}

/** "Simular disparo recordatorio 48 hs" (solo ADMIN, sobre su negocio). */
export function useSimularRecordatorio() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (turnoId?: string) =>
      (
        await api.post<RecordatorioSimulacion>('/admin/notificaciones/recordatorio-48hs/simular', null, {
          params: turnoId ? { turnoId } : {},
        })
      ).data,
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['notificaciones'] });
    },
  });
}
