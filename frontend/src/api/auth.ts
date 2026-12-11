import { useMutation } from '@tanstack/react-query';
import { api } from './client';
import type { AuthResponse, LoginRequest, RegistroClienteRequest, RegistroNegocioRequest } from './types';

export function useLogin() {
  return useMutation({
    mutationFn: async (req: LoginRequest) => (await api.post<AuthResponse>('/auth/login', req)).data,
  });
}

export function useRegistroCliente() {
  return useMutation({
    mutationFn: async (req: RegistroClienteRequest) =>
      (await api.post<AuthResponse>('/auth/registro-cliente', req)).data,
  });
}

export function useRegistroNegocio() {
  return useMutation({
    mutationFn: async (req: RegistroNegocioRequest) =>
      (await api.post<AuthResponse>('/publico/registro-negocio', req)).data,
  });
}
