import { Sparkles, type LucideIcon } from 'lucide-react';

/**
 * Ilustración de marca (MASTER §1.5 y §5): composición de íconos Lucide en un círculo con el
 * gradiente esmeralda → cielo. Es decorativa: todo va con aria-hidden.
 */
export function IlustracionMarca({ icono: Icono, secundario: Secundario = Sparkles, tamanio = 'md' }: { icono: LucideIcon; secundario?: LucideIcon; tamanio?: 'md' | 'lg' }) {
  const grande = tamanio === 'lg';
  return (
    <div aria-hidden className={`relative ${grande ? 'size-40' : 'size-28'}`}>
      <div className="absolute inset-0 rounded-full bg-linear-to-br from-accent/25 via-secondary/15 to-transparent" />
      <div className="absolute inset-3 rounded-full border border-dashed border-accent/40" />
      <div className={`absolute left-1/2 top-1/2 flex -translate-x-1/2 -translate-y-1/2 items-center justify-center rounded-full bg-white shadow-card ${grande ? 'size-20' : 'size-14'}`}>
        <Icono className={`${grande ? 'size-10' : 'size-7'} text-accent-strong`} strokeWidth={1.75} />
      </div>
      <span className={`absolute right-1 top-2 flex items-center justify-center rounded-full bg-white shadow-card ${grande ? 'size-11' : 'size-8'}`}>
        <Secundario className={`${grande ? 'size-5' : 'size-4'} text-secondary-strong`} />
      </span>
      <span className={`absolute bottom-3 left-1 rounded-full bg-warning ${grande ? 'size-4' : 'size-3'}`} />
      <span className={`absolute bottom-1 right-6 rounded-full bg-secondary/60 ${grande ? 'size-3' : 'size-2'}`} />
    </div>
  );
}
