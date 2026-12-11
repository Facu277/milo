import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AuthResponse } from '../api/types';
import { sessionStore } from './session';

function auth(token = 'jwt-de-prueba', expiraEn = new Date(Date.now() + 60 * 60 * 1000).toISOString()): AuthResponse {
  return {
    token,
    tipoToken: 'Bearer',
    expiraEn,
    expiraEnSegundos: 3600,
    usuario: { id: 'u1', nombre: 'Juan', email: 'juan@example.com', rol: 'CLIENTE', negocioId: null, negocioNombre: null },
  };
}

describe('sesión en memoria', () => {
  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
  });
  afterEach(() => {
    sessionStore.cerrar();
    vi.restoreAllMocks();
    vi.useRealTimers();
  });

  it('guarda el JWT solo en memoria: nunca en localStorage, sessionStorage ni cookies', () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    sessionStore.iniciar(auth('secreto-123'));

    expect(sessionStore.token()).toBe('secreto-123');
    expect(setItem).not.toHaveBeenCalled();
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
    expect(document.cookie).not.toContain('secreto-123');
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('secreto-123');
  });

  it('cerrar la sesión borra el token y registra el motivo', () => {
    sessionStore.iniciar(auth());
    sessionStore.cerrar('no-autorizado');
    expect(sessionStore.token()).toBeNull();
    expect(sessionStore.obtener()).toBeNull();
    expect(sessionStore.motivoUltimoCierre()).toBe('no-autorizado');
  });

  it('reemplaza el token (p. ej. tras rectificar el email) y notifica a los suscriptores', () => {
    const oyente = vi.fn();
    const desuscribir = sessionStore.suscribir(oyente);
    sessionStore.iniciar(auth('viejo'));
    sessionStore.iniciar(auth('nuevo'));
    expect(sessionStore.token()).toBe('nuevo');
    expect(oyente).toHaveBeenCalledTimes(2);
    desuscribir();
  });

  it('cierra la sesión sola cuando vence el JWT', () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date('2026-12-11T10:00:00Z'));
    sessionStore.iniciar(auth('expira', '2026-12-11T12:00:00Z'));
    vi.advanceTimersByTime(2 * 60 * 60 * 1000 - 1);
    expect(sessionStore.token()).toBe('expira');
    vi.advanceTimersByTime(1);
    expect(sessionStore.token()).toBeNull();
    expect(sessionStore.motivoUltimoCierre()).toBe('expirada');
  });
});
