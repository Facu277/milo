import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useMemo, useSyncExternalStore, type ReactNode } from 'react';
import type { AuthResponse } from '../api/types';
import { AuthContext, type AuthContextValue } from './context';
import { sessionStore } from './session';

function suscribir(cb: () => void) {
  return sessionStore.suscribir(cb);
}
function snapshot() {
  return sessionStore.obtener();
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const sesion = useSyncExternalStore(suscribir, snapshot, snapshot);
  const queryClient = useQueryClient();

  const iniciarSesion = useCallback(
    (auth: AuthResponse) => {
      // Datos cacheados de otra cuenta no deben verse con la nueva sesión.
      queryClient.clear();
      sessionStore.iniciar(auth);
    },
    [queryClient],
  );

  const cerrarSesion = useCallback(() => {
    sessionStore.cerrar('manual');
    queryClient.clear();
  }, [queryClient]);

  const valor = useMemo<AuthContextValue>(
    () => ({
      sesion,
      usuario: sesion?.usuario ?? null,
      rol: sesion?.usuario.rol ?? null,
      iniciarSesion,
      cerrarSesion,
    }),
    [sesion, iniciarSesion, cerrarSesion],
  );

  return <AuthContext.Provider value={valor}>{children}</AuthContext.Provider>;
}
