import { useEffect, useRef } from 'react';
import { msRestantesBloqueo } from './reglas';
import { useAhora } from './reloj';

/**
 * Tiempo restante del bloqueo de 10 minutos, recalculado cada segundo desde
 * {@code bloqueoExpiraEn} (servidor). Llama a {@code onExpirar} una sola vez al llegar a 0.
 */
export function useCuentaRegresiva(bloqueoExpiraEn: string | null | undefined, desfaseMs: number, onExpirar?: () => void) {
  const ahora = useAhora();
  const restanteMs = msRestantesBloqueo(bloqueoExpiraEn, ahora, desfaseMs);
  const expirado = Boolean(bloqueoExpiraEn) && restanteMs <= 0;
  const avisado = useRef(false);
  const callback = useRef(onExpirar);

  useEffect(() => {
    callback.current = onExpirar;
  }, [onExpirar]);

  useEffect(() => {
    if (expirado && !avisado.current) {
      avisado.current = true;
      callback.current?.();
    }
  }, [expirado]);

  return { restanteMs, expirado };
}
