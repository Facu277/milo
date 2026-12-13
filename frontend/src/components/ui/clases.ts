/**
 * Clases de botón compartidas (también para <Link> con aspecto de botón).
 *
 * MASTER §5: alto mínimo 48 px (44 px en `sm`, para acciones dentro de tarjetas y tablas),
 * texto claro (íconos solo si aportan información), estados hover/active/focus/disabled. Una sola acción principal por vista:
 * `acento` (emerald) es el CTA; `primario` (slate oscuro) queda para la acción fuerte secundaria.
 */
export type Variante = 'primario' | 'acento' | 'secundario' | 'peligro' | 'peligro-borde' | 'fantasma';

const VARIANTES: Record<Variante, string> = {
  primario: 'bg-primary text-white hover:bg-primary/90',
  // Texto oscuro sobre Emerald 500: 5.8:1 (WCAG AA).
  acento: 'bg-accent text-primary hover:bg-[color-mix(in_srgb,var(--color-accent)_88%,var(--color-primary))]',
  secundario: 'bg-white text-primary border border-borde-fuerte hover:border-primary/40 hover:bg-primary/5',
  // Blanco sobre danger-strong (#B91C1C): 6,47:1.
  peligro: 'bg-danger-strong text-white hover:bg-danger-strong/90',
  'peligro-borde': 'bg-white text-danger-strong border border-danger/70 hover:bg-danger/10',
  fantasma: 'text-secondary-strong underline-offset-4 hover:underline',
};

export const TAMANIOS = {
  sm: 'min-h-11 min-w-11 px-4 py-2 text-sm gap-2',
  md: 'min-h-12 px-5 py-2.5 text-md gap-2',
  lg: 'min-h-14 px-6 py-3 text-md gap-2.5',
} as const;

export type Tamanio = keyof typeof TAMANIOS;

export function clasesBoton(variante: Variante = 'primario', tamanio: Tamanio = 'md'): string {
  return `inline-flex items-center justify-center rounded-control font-semibold leading-tight text-center transition duration-200 ease-out active:translate-y-px disabled:cursor-not-allowed disabled:opacity-50 disabled:shadow-none disabled:active:translate-y-0 ${VARIANTES[variante]} ${TAMANIOS[tamanio]}`;
}
