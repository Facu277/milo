/** Clases de botón compartidas (también para <Link> con aspecto de botón). */
export type Variante = 'primario' | 'acento' | 'secundario' | 'peligro' | 'peligro-borde' | 'fantasma';

const VARIANTES: Record<Variante, string> = {
  primario: 'bg-primary text-white hover:bg-primary/90',
  // Texto oscuro sobre Emerald 500: 5.8:1 (WCAG AA).
  acento: 'bg-accent text-primary hover:bg-accent/85 font-semibold',
  secundario: 'bg-white text-primary border border-primary/25 hover:bg-primary/5',
  peligro: 'bg-danger-strong text-white hover:bg-danger-strong/90',
  'peligro-borde': 'bg-white text-danger-strong border border-danger hover:bg-danger/10',
  fantasma: 'text-secondary-strong hover:bg-secondary/10',
};

export const TAMANIOS = {
  sm: 'px-2.5 py-1.5 text-sm gap-1.5',
  md: 'px-4 py-2 text-sm gap-2',
  lg: 'px-5 py-3 text-base gap-2',
} as const;

export type Tamanio = keyof typeof TAMANIOS;

export function clasesBoton(variante: Variante = 'primario', tamanio: Tamanio = 'md'): string {
  return `inline-flex items-center justify-center rounded-lg font-medium transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${VARIANTES[variante]} ${TAMANIOS[tamanio]}`;
}

