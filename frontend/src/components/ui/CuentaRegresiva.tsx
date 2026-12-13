import { useEffect, useState } from 'react';
import { avisoInicioCheckout, avisoTiempoRestante, formatMinSeg, msRestantesBloqueo } from '../../lib/reglas';
import { useCuentaRegresiva } from '../../lib/useCuentaRegresiva';

/**
 * Las regiones vivas se llenan un instante después de montarse: si el texto ya está cuando la
 * región aparece en el DOM, NVDA/JAWS no lo anuncian.
 */
export const DEMORA_AVISO_INICIAL_MS = 500;

/** Contador del checkout (10:00 → 00:00) en color de advertencia. */
export function CuentaRegresiva({
  bloqueoExpiraEn,
  desfaseMs = 0,
  onExpirar,
  compacto = false,
}: {
  bloqueoExpiraEn: string | null | undefined;
  desfaseMs?: number;
  onExpirar?: () => void;
  compacto?: boolean;
}) {
  const { restanteMs } = useCuentaRegresiva(bloqueoExpiraEn, desfaseMs, onExpirar);
  const texto = formatMinSeg(restanteMs);
  const critico = restanteMs < 60_000;
  // null = las regiones vivas todavía no están listas para anunciar.
  const [avisoInicio, setAvisoInicio] = useState<string | null>(null);
  useEffect(() => {
    if (compacto) return;
    const t = setTimeout(() => setAvisoInicio(avisoInicioCheckout(msRestantesBloqueo(bloqueoExpiraEn, Date.now(), desfaseMs))), DEMORA_AVISO_INICIAL_MS);
    return () => clearTimeout(t);
  }, [bloqueoExpiraEn, desfaseMs, compacto]);
  const listo = avisoInicio !== null;

  if (compacto) {
    return (
      <span role="timer" aria-label={`Tiempo restante para pagar: ${texto}`} className="inline-flex min-h-11 items-center rounded-control bg-warning px-3 py-1 font-display text-lg font-bold text-primary tabular-nums">
        {texto}
      </span>
    );
  }

  return (
    <div className={`flex flex-wrap items-center justify-between gap-x-6 gap-y-2 rounded-card border-2 bg-warning-suave px-5 py-4 text-primary ${critico ? 'border-danger' : 'border-warning'}`}>
      <div className="min-w-0 max-w-md">
        <p className="text-md font-bold">Tenés este horario reservado</p>
        <p className="text-sm font-medium">Si no completás el pago antes de que llegue a 00:00, el horario se libera.</p>
        {/* WCAG 2.2.1: el límite de 10 minutos se anuncia al empezar (polite, no interrumpe el título). */}
        <p className="sr-only" aria-live="polite" aria-atomic="true" data-testid="aviso-inicio">
          {avisoInicio}
        </p>
        <p className="sr-only" aria-live="assertive" aria-atomic="true" data-testid="aviso-tiempo">
          {listo ? avisoTiempoRestante(restanteMs) : ''}
        </p>
      </div>
      <p role="timer" aria-label={`Tiempo restante para pagar: ${texto}`} className={`font-display text-5xl font-bold tabular-nums sm:text-6xl ${critico ? 'text-danger-strong' : 'text-primary'}`} data-testid="cuenta-regresiva">
        {texto}
      </p>
    </div>
  );
}
