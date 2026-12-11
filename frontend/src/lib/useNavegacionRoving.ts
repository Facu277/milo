import { useCallback, useRef, type KeyboardEvent } from 'react';

/**
 * Teclas que mueven la selección:
 * - `ambas`: patrón *radio group* de ARIA APG (las cuatro flechas).
 * - `horizontal`: patrón *tabs* de ARIA APG con `aria-orientation="horizontal"` (izquierda/derecha).
 */
export type OrientacionRoving = 'ambas' | 'horizontal';

export interface OpcionesRoving<T> {
  /** Opciones del grupo, en el orden en que se muestran. */
  opciones: readonly T[];
  /** Índice de la opción seleccionada; -1 (o fuera de rango) si no hay ninguna. */
  seleccionado: number;
  /** Opciones que se saltean (siguen visibles, pero no reciben foco ni se seleccionan). */
  deshabilitada?: (opcion: T, indice: number) => boolean;
  /** Se llama al moverse con las flechas o Home/End (selección automática, como en APG). */
  onSeleccionar: (opcion: T, indice: number) => void;
  orientacion?: OrientacionRoving;
}

export interface PropsOpcionRoving {
  ref: (el: HTMLElement | null) => void;
  tabIndex: 0 | -1;
  onKeyDown: (e: KeyboardEvent<HTMLElement>) => void;
}

const SIEMPRE_HABILITADA = () => false;

/** Índice habilitado más cercano partiendo de {@code desde} en la dirección {@code paso}, con vuelta. */
export function siguienteHabilitado(desde: number, paso: 1 | -1, cantidad: number, deshabilitada: (i: number) => boolean): number {
  for (let k = 1; k <= cantidad; k++) {
    const i = (((desde + paso * k) % cantidad) + cantidad) % cantidad;
    if (!deshabilitada(i)) return i;
  }
  return -1;
}

/**
 * *Roving tabindex* para grupos de opciones (ARIA APG "Radio Group" y "Tabs"):
 * - el grupo es **un solo tab stop**: la opción seleccionada (o la primera habilitada si no hay
 *   selección) tiene `tabIndex=0` y el resto `-1`;
 * - las flechas mueven el foco **y seleccionan** la opción siguiente/anterior, con vuelta al
 *   principio/final;
 * - `Home`/`End` van a la primera/última opción;
 * - las opciones deshabilitadas se saltean.
 *
 * Uso: `const roving = useNavegacionRoving({...}); <button {...roving.propsOpcion(i)} />`.
 * Espacio/Enter siguen funcionando por el `onClick` del botón.
 */
export function useNavegacionRoving<T>({ opciones, seleccionado, deshabilitada: deshabilitadaOpcion = SIEMPRE_HABILITADA, onSeleccionar, orientacion = 'ambas' }: OpcionesRoving<T>) {
  const refs = useRef<(HTMLElement | null)[]>([]);
  const cantidad = opciones.length;
  const deshabilitada = (i: number) => {
    const opcion = opciones[i];
    return opcion === undefined || deshabilitadaOpcion(opcion, i);
  };
  const habilitada = (i: number) => i >= 0 && i < cantidad && !deshabilitada(i);
  const tabStop = habilitada(seleccionado) ? seleccionado : siguienteHabilitado(-1, 1, cantidad, deshabilitada);

  const destino = (actual: number, tecla: string): number | null => {
    const adelante = orientacion === 'ambas' ? ['ArrowRight', 'ArrowDown'] : ['ArrowRight'];
    const atras = orientacion === 'ambas' ? ['ArrowLeft', 'ArrowUp'] : ['ArrowLeft'];
    if (adelante.includes(tecla)) return siguienteHabilitado(actual, 1, cantidad, deshabilitada);
    if (atras.includes(tecla)) return siguienteHabilitado(actual, -1, cantidad, deshabilitada);
    if (tecla === 'Home') return siguienteHabilitado(-1, 1, cantidad, deshabilitada);
    if (tecla === 'End') return siguienteHabilitado(cantidad, -1, cantidad, deshabilitada);
    return null;
  };

  const registrar = useCallback(
    (i: number) => (el: HTMLElement | null) => {
      refs.current[i] = el;
    },
    [],
  );

  const propsOpcion = (i: number): PropsOpcionRoving => ({
    ref: registrar(i),
    tabIndex: i === tabStop ? 0 : -1,
    onKeyDown: (e) => {
      if (e.altKey || e.ctrlKey || e.metaKey) return;
      const d = destino(i, e.key);
      if (d === null) return;
      e.preventDefault();
      if (d < 0) return;
      refs.current[d]?.focus();
      const opcion = opciones[d];
      if (d !== seleccionado && opcion !== undefined) onSeleccionar(opcion, d);
    },
  });

  return { propsOpcion, tabStop };
}
