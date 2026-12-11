import { useEffect, type RefObject } from 'react';

/**
 * Tras una validación fallida mueve el foco al primer campo con {@code aria-invalid="true"}:
 * el lector de pantalla anuncia su etiqueta y el mensaje de error (aria-describedby). Se
 * dispara cada vez que cambia {@code intento} (un contador que el formulario incrementa al
 * rechazar el envío), así un segundo intento fallido también reubica el foco.
 */
export function useEnfocarPrimerError(contenedor: RefObject<HTMLElement | null>, intento: number): void {
  useEffect(() => {
    if (intento === 0) return;
    contenedor.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus();
  }, [contenedor, intento]);
}
