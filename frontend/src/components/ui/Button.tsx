import { LoaderCircle } from 'lucide-react';
import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { clasesBoton, type Tamanio, type Variante } from './clases';

interface Props extends ButtonHTMLAttributes<HTMLButtonElement> {
  variante?: Variante;
  tamanio?: Tamanio;
  cargando?: boolean;
  /** Texto mientras carga (p. ej. "Guardando…"); si no se indica, se mantiene el texto del botón. */
  textoCargando?: string;
  icono?: ReactNode;
}

export function Button({
  variante = 'primario',
  tamanio = 'md',
  cargando = false,
  textoCargando,
  icono,
  children,
  className = '',
  disabled,
  type = 'button',
  ...rest
}: Props) {
  return (
    <button
      type={type}
      className={`${clasesBoton(variante, tamanio)} ${className}`}
      disabled={disabled || cargando}
      aria-busy={cargando || undefined}
      {...rest}
    >
      {cargando ? <LoaderCircle className="size-5 shrink-0 animate-spin" aria-hidden /> : icono}
      {cargando && textoCargando ? textoCargando : children}
    </button>
  );
}
