import type { HTMLAttributes, ReactNode } from 'react';

export function Card({ className = '', children, ...rest }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={`min-w-0 rounded-card border border-borde bg-white p-5 sm:p-6 ${className}`} {...rest}>
      {children}
    </div>
  );
}

/**
 * Encabezado de página (MASTER §5): H1 grande + una línea de instrucción en segunda persona
 * ("Acá ves tus turnos. Tocá uno para…"). `antes` es para el link de volver o un breadcrumb;
 * `acciones`, para la acción principal de la vista (una sola primaria).
 */
export function PageHeader({
  titulo,
  descripcion,
  acciones,
  antes,
  etiqueta,
}: {
  titulo: ReactNode;
  descripcion?: ReactNode;
  acciones?: ReactNode;
  antes?: ReactNode;
  /** Contexto de la vista (p. ej. el nombre del negocio); se muestra debajo del título, no como "eyebrow". */
  etiqueta?: ReactNode;
}) {
  return (
    <header className="mb-6 space-y-3 border-b border-borde pb-6 sm:mb-8">
      {antes}
      <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-4">
        <div className="min-w-0 max-w-3xl">
          <h1 className="text-3xl font-bold text-primary md:text-4xl">{titulo}</h1>
          {etiqueta && <p className="mt-1 text-md font-semibold text-accent-strong">{etiqueta}</p>}
          {descripcion && <div className="mt-2 max-w-[68ch] text-md text-primary/75">{descripcion}</div>}
        </div>
        {acciones && <div className="flex flex-wrap items-end gap-3">{acciones}</div>}
      </div>
    </header>
  );
}

/** Título de sección (H2) con una línea de ayuda opcional. */
export function SeccionTitulo({ id, titulo, ayuda, className = '' }: { id?: string; titulo: ReactNode; ayuda?: ReactNode; className?: string }) {
  return (
    <div className={`mb-4 ${className}`}>
      <h2 id={id} className="text-2xl font-bold md:text-3xl">
        {titulo}
      </h2>
      {ayuda && <p className="mt-1 text-md text-primary/75">{ayuda}</p>}
    </div>
  );
}

/** Métrica: la cifra manda (display, tabular) y la etiqueta la nombra. `icono` ya no se dibuja. */
export function Stat({ etiqueta, valor, detalle }: { etiqueta: string; valor: ReactNode; detalle?: ReactNode; icono?: ReactNode }) {
  return (
    <div className="min-w-0 border-l-2 border-accent bg-white py-3 pl-4 pr-3">
      <p className="text-sm font-semibold text-primary/75">{etiqueta}</p>
      <p className="mt-1 font-display text-3xl font-bold break-words text-primary tabular-nums md:text-4xl">{valor}</p>
      {detalle && <p className="mt-1 text-sm text-primary/75">{detalle}</p>}
    </div>
  );
}
