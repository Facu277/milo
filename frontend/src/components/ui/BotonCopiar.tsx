import { Check, Copy } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';

type Estado = 'listo' | 'copiado' | 'error';

const VOLVER_A_LISTO_MS = 2_000;

/**
 * Copia un valor al portapapeles. La etiqueta accesible nombra QUÉ se copia ("Copiar CBU"),
 * el resultado se anuncia en una región aria-live y un fallo del portapapeles (permiso
 * denegado, contexto no seguro, navegador sin API) muestra un aviso para copiar a mano.
 * El valor nunca se loguea.
 */
export function BotonCopiar({ valor, etiqueta }: { valor: string; etiqueta: string }) {
  const [estado, setEstado] = useState<Estado>('listo');
  const temporizador = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);

  useEffect(() => () => clearTimeout(temporizador.current), []);

  const copiar = async () => {
    clearTimeout(temporizador.current);
    let ok = false;
    try {
      if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(valor);
        ok = true;
      }
    } catch {
      ok = false;
    }
    setEstado(ok ? 'copiado' : 'error');
    temporizador.current = setTimeout(() => setEstado('listo'), ok ? VOLVER_A_LISTO_MS : VOLVER_A_LISTO_MS * 3);
  };

  const copiado = estado === 'copiado';
  return (
    <span className="inline-flex flex-col items-end">
      <button
        type="button"
        onClick={() => void copiar()}
        aria-label={copiado ? `${etiqueta}: copiado` : `Copiar ${etiqueta}`}
        className={`inline-flex min-h-11 items-center gap-1.5 rounded-control border px-3 py-1.5 text-sm font-semibold transition-colors ${
          copiado ? 'border-accent bg-accent/10 text-accent-strong' : 'border-borde-fuerte bg-white text-primary hover:bg-primary/5'
        }`}
      >
        {copiado ? <Check className="size-4" aria-hidden /> : <Copy className="size-4" aria-hidden />}
        {copiado ? 'Copiado' : 'Copiar'}
      </button>
      <span role="status" aria-live="polite" className={estado === 'error' ? 'mt-1 max-w-56 text-right text-sm font-semibold text-danger-strong' : 'sr-only'}>
        {estado === 'copiado' && `${etiqueta} copiado al portapapeles.`}
        {estado === 'error' && `No pudimos copiar el ${etiqueta}. Seleccionalo y copialo a mano.`}
      </span>
    </span>
  );
}
