import { Timer } from 'lucide-react';
import { useEffect, useState } from 'react';
import { avisoInicioCheckout, avisoTiempoRestante, formatMinSeg, msRestantesBloqueo } from '../../lib/reglas';
import { useCuentaRegresiva } from '../../lib/useCuentaRegresiva';

/**
 * Las regiones vivas se llenan un instante después de montarse: si el texto ya está cuando la
 * región aparece en el DOM, NVDA/JAWS no lo anuncian.
 */
export const DEMORA_AVISO_INICIAL_MS = 500;

/** Contador del checkout (15:00 → 00:00) en color de advertencia. */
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
      <span role="timer" aria-label={`Tiempo restante para pagar: ${texto}`} className="inline-flex items-center gap-1 rounded-md bg-warning px-2 py-0.5 font-mono text-sm font-bold text-primary">
        <Timer className="size-4" aria-hidden />
        {texto}
      </span>
    );
  }

  return (
    <div className={`flex items-center gap-4 rounded-xl bg-warning p-4 text-primary ${critico ? 'ring-4 ring-danger' : ''}`}>
      <Timer className="size-8 shrink-0" aria-hidden />
      <div>
        <p className="text-sm font-semibold">Tenés este horario reservado por</p>
        <p role="timer" aria-label={`Tiempo restante para pagar: ${texto}`} className="font-mono text-4xl font-bold tabular-nums" data-testid="cuenta-regresiva">
          {texto}
        </p>
        <p className="text-xs">Si no completás el pago antes de que llegue a 00:00, el horario se libera.</p>
        {/* WCAG 2.2.1: el límite de 15 minutos se anuncia al empezar (polite, no interrumpe el título). */}
        <p className="sr-only" aria-live="polite" aria-atomic="true" data-testid="aviso-inicio">
          {avisoInicio}
        </p>
        <p className="sr-only" aria-live="assertive" aria-atomic="true" data-testid="aviso-tiempo">
          {listo ? avisoTiempoRestante(restanteMs) : ''}
        </p>
      </div>
    </div>
  );
}
