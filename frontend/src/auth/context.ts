import { createContext } from 'react';
import type { AuthResponse, Rol, Usuario } from '../api/types';
import type { Sesion } from './session';

export interface AuthContextValue {
  sesion: Sesion | null;
  usuario: Usuario | null;
  rol: Rol | null;
  iniciarSesion: (auth: AuthResponse) => void;
  cerrarSesion: () => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);
