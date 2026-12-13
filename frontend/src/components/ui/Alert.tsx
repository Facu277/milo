import type { ReactNode } from 'react';

type Tipo = 'info' | 'exito' | 'advertencia' | 'peligro';

/** El tipo se comunica con el título (texto) y una barra lateral de color; sin íconos. */
const ESTILOS: Record<Tipo, string> = {
  info: 'border-l-secondary bg-secondary-suave',
  exito: 'border-l-accent bg-accent-suave',
  advertencia: 'border-l-warning bg-warning-suave',
  peligro: 'border-l-danger bg-danger-suave',
};

export function Alert({ tipo = 'info', titulo, children, className = '' }: { tipo?: Tipo; titulo?: ReactNode; children?: ReactNode; className?: string }) {
  return (
    <div
      role={tipo === 'peligro' || tipo === 'advertencia' ? 'alert' : 'status'}
      className={`min-w-0 space-y-1 rounded-control border-l-4 px-4 py-3 text-sm text-primary ${ESTILOS[tipo]} ${className}`}
    >
      {titulo && <p className="text-md font-bold">{titulo}</p>}
      {children && <div>{children}</div>}
    </div>
  );
}
