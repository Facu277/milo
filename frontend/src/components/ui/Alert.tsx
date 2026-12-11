import { AlertTriangle, CheckCircle2, Info, XCircle } from 'lucide-react';
import type { ReactNode } from 'react';

type Tipo = 'info' | 'exito' | 'advertencia' | 'peligro';

const ESTILOS: Record<Tipo, { caja: string; icono: ReactNode }> = {
  info: { caja: 'border-secondary/40 bg-secondary/10', icono: <Info className="size-6 shrink-0 text-secondary-strong" aria-hidden /> },
  exito: { caja: 'border-accent/40 bg-accent/10', icono: <CheckCircle2 className="size-6 shrink-0 text-accent-strong" aria-hidden /> },
  advertencia: { caja: 'border-warning/50 bg-warning/10', icono: <AlertTriangle className="size-6 shrink-0 text-warning-strong" aria-hidden /> },
  peligro: { caja: 'border-danger/40 bg-danger/10', icono: <XCircle className="size-6 shrink-0 text-danger-strong" aria-hidden /> },
};

export function Alert({ tipo = 'info', titulo, children, className = '' }: { tipo?: Tipo; titulo?: ReactNode; children?: ReactNode; className?: string }) {
  const { caja, icono } = ESTILOS[tipo];
  return (
    <div role={tipo === 'peligro' || tipo === 'advertencia' ? 'alert' : 'status'} className={`flex gap-3 rounded-control border p-4 text-sm text-primary ${caja} ${className}`}>
      {icono}
      <div className="min-w-0 space-y-1">
        {titulo && <p className="text-md font-bold">{titulo}</p>}
        {children && <div>{children}</div>}
      </div>
    </div>
  );
}
