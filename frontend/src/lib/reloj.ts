import { useSyncExternalStore } from 'react';

/**
 * Reloj compartido de la app: un único intervalo de 1 s para todos los contadores. Los
 * componentes leen "ahora" con {@link useAhora}, sin llamar a Date.now() durante el render.
 */
let ahora = Date.now();
let intervalo: ReturnType<typeof setInterval> | undefined;
const oyentes = new Set<() => void>();

function tick(): void {
  ahora = Date.now();
  oyentes.forEach((o) => o());
}

function suscribir(oyente: () => void): () => void {
  oyentes.add(oyente);
  if (oyentes.size === 1) {
    ahora = Date.now();
    intervalo = setInterval(tick, 1000);
  }
  return () => {
    oyentes.delete(oyente);
    if (oyentes.size === 0) {
      clearInterval(intervalo);
      intervalo = undefined;
    }
  };
}

function snapshot(): number {
  return ahora;
}

/** Milisegundos epoch, actualizados cada segundo. */
export function useAhora(): number {
  return useSyncExternalStore(suscribir, snapshot, snapshot);
}

/** Solo para tests: fuerza una lectura inmediata del reloj. */
export function sincronizarReloj(): void {
  tick();
}
