import type { HTMLAttributes, ReactNode } from 'react';

export function Card({ className = '', children, ...rest }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={`rounded-xl border border-primary/10 bg-white p-5 shadow-sm ${className}`} {...rest}>
      {children}
    </div>
  );
}

export function PageHeader({ titulo, descripcion, acciones }: { titulo: string; descripcion?: ReactNode; acciones?: ReactNode }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-bold text-primary">{titulo}</h1>
        {descripcion && <p className="mt-1 text-sm text-primary/70">{descripcion}</p>}
      </div>
      {acciones && <div className="flex flex-wrap gap-2">{acciones}</div>}
    </div>
  );
}

export function Stat({ etiqueta, valor, detalle, icono }: { etiqueta: string; valor: ReactNode; detalle?: ReactNode; icono?: ReactNode }) {
  return (
    <Card className="flex items-start gap-3">
      {icono && <div className="rounded-lg bg-primary/5 p-2 text-primary">{icono}</div>}
      <div className="min-w-0">
        <p className="text-xs font-medium uppercase tracking-wide text-primary/60">{etiqueta}</p>
        <p className="mt-1 text-2xl font-bold text-primary">{valor}</p>
        {detalle && <p className="mt-0.5 text-xs text-primary/60">{detalle}</p>}
      </div>
    </Card>
  );
}
