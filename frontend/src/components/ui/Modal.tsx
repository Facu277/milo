import { X } from 'lucide-react';
import { useEffect, useId, useRef, type ReactNode } from 'react';

/**
 * Diálogo modal accesible: role="dialog", aria-modal, foco inicial dentro, Escape cierra y el
 * foco vuelve al elemento que lo abrió.
 */
export function Modal({
  abierto,
  titulo,
  onCerrar,
  children,
  pie,
  tono = 'normal',
}: {
  abierto: boolean;
  titulo: string;
  onCerrar: () => void;
  children: ReactNode;
  pie?: ReactNode;
  tono?: 'normal' | 'peligro';
}) {
  const idTitulo = useId();
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!abierto) return;
    const previo = document.activeElement as HTMLElement | null;
    const nodo = ref.current;
    const enfocable = nodo?.querySelector<HTMLElement>('input, textarea, select, button:not([data-cerrar])');
    (enfocable ?? nodo)?.focus();
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onCerrar();
    };
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('keydown', onKey);
      previo?.focus?.();
    };
  }, [abierto, onCerrar]);

  if (!abierto) return null;
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-primary/60 p-4" onMouseDown={(e) => e.target === e.currentTarget && onCerrar()}>
      <div
        ref={ref}
        role="dialog"
        aria-modal="true"
        aria-labelledby={idTitulo}
        tabIndex={-1}
        className={`max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-xl bg-white shadow-xl ${tono === 'peligro' ? 'border-t-4 border-danger' : ''}`}
      >
        <div className="flex items-start justify-between gap-4 border-b border-primary/10 px-5 py-4">
          <h2 id={idTitulo} className="text-lg font-semibold text-primary">
            {titulo}
          </h2>
          <button type="button" data-cerrar onClick={onCerrar} className="rounded p-1 text-primary/60 hover:bg-primary/5" aria-label="Cerrar">
            <X className="size-5" aria-hidden />
          </button>
        </div>
        <div className="space-y-4 px-5 py-4">{children}</div>
        {pie && <div className="flex flex-wrap justify-end gap-2 border-t border-primary/10 px-5 py-3">{pie}</div>}
      </div>
    </div>
  );
}
