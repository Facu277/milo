import { useContext } from 'react';
import { AuthContext, type AuthContextValue } from './context';
import type { Rol } from '../api/types';

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth debe usarse dentro de <AuthProvider>.');
  }
  return ctx;
}

/** Panel de inicio de cada rol. */
export function rutaInicioPorRol(rol: Rol | null | undefined): string {
  switch (rol) {
    case 'OWNER':
      return '/owner';
    case 'ADMIN':
      return '/admin';
    case 'EMPLEADO':
      return '/empleado';
    case 'CLIENTE':
      return '/mis-turnos';
    default:
      return '/';
  }
}
