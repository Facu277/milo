import { Check } from 'lucide-react';
import type { PasoStepper } from './pasos';

/**
 * Indicador de pasos: "Paso 2 de 4 · Elegí quién te atiende", barra de progreso y pasos
 * numerados. El paso actual lleva aria-current="step"; los anteriores, el texto "completado"
 * para lectores (el tilde es decorativo). `actual` empieza en 1.
 */
export function Stepper({ pasos, actual, etiqueta = 'Pasos de la reserva' }: { pasos: PasoStepper[]; actual: number; etiqueta?: string }) {
  const total = pasos.length;
  const indice = Math.min(Math.max(actual, 1), total);
  const paso = pasos[indice - 1];
  const progreso = indice / total;

  return (
    <div role="group" aria-label={etiqueta} className="rounded-card border border-borde bg-white p-4 shadow-card sm:p-5">
      <p className="text-md">
        <span className="font-bold text-accent-strong">
          Paso {indice} de {total}
        </span>
        <span className="text-primary/75"> · </span>
        <span className="font-semibold">{paso?.instruccion}</span>
      </p>
      <div className="mt-3 h-2 overflow-hidden rounded-full bg-primary/10" aria-hidden>
        <div className="h-full w-full origin-left rounded-full bg-linear-to-r from-accent to-secondary transition-transform duration-300 ease-out" style={{ transform: `scaleX(${progreso})` }} />
      </div>
      <ol className="mt-4 grid grid-cols-4 gap-2">
        {pasos.map((p, i) => {
          const n = i + 1;
          const hecho = n < indice;
          const esActual = n === indice;
          return (
            <li key={p.nombre} aria-current={esActual ? 'step' : undefined} className="flex min-w-0 flex-col items-center gap-1.5 text-center sm:flex-row sm:text-left">
              <span
                aria-hidden
                className={`flex size-8 shrink-0 items-center justify-center rounded-full text-sm font-bold ${
                  hecho ? 'bg-accent text-primary' : esActual ? 'bg-primary text-white ring-4 ring-accent/30' : 'bg-primary/5 text-primary/75 ring-1 ring-inset ring-primary/20'
                }`}
              >
                {hecho ? <Check className="size-4" strokeWidth={3} /> : n}
              </span>
              <span className={`text-xs leading-tight sm:text-sm ${esActual ? 'font-bold text-primary' : 'text-primary/75'}`}>
                {p.nombre}
                {hecho && <span className="sr-only"> (completado)</span>}
                {esActual && <span className="sr-only"> (paso actual)</span>}
              </span>
            </li>
          );
        })}
      </ol>
    </div>
  );
}
