import { ChevronLeft, ChevronRight } from 'lucide-react';
import { useEffect, useRef, useState, type KeyboardEvent } from 'react';
import { capitalizar, formatFechaLarga, sumarDias } from '../../lib/format';

/** Días hacia adelante que se pueden reservar (hoy incluido). */
export const DIAS_RESERVABLES = 60;

const DIAS_SEMANA = [
  { corto: 'L', largo: 'lunes' },
  { corto: 'M', largo: 'martes' },
  { corto: 'M', largo: 'miércoles' },
  { corto: 'J', largo: 'jueves' },
  { corto: 'V', largo: 'viernes' },
  { corto: 'S', largo: 'sábado' },
  { corto: 'D', largo: 'domingo' },
] as const;

const formatoMes = new Intl.DateTimeFormat('es-AR', { month: 'long', year: 'numeric', timeZone: 'UTC' });

/** "2026-12" del día dado. */
const mesDe = (fecha: string) => fecha.slice(0, 7);

function sumarMeses(mes: string, n: number): string {
  const [a, m] = mes.split('-').map(Number);
  const d = new Date(Date.UTC(a ?? 1970, (m ?? 1) - 1 + n, 1));
  return d.toISOString().slice(0, 7);
}

/** Días del mes ("yyyy-MM-dd") y cuántas celdas vacías van antes (semana de lunes a domingo). */
function diasDelMes(mes: string): { dias: string[]; vacias: number } {
  const [a, m] = mes.split('-').map(Number);
  const primero = new Date(Date.UTC(a ?? 1970, (m ?? 1) - 1, 1));
  const cantidad = new Date(Date.UTC(a ?? 1970, m ?? 1, 0)).getUTCDate();
  const dias = Array.from({ length: cantidad }, (_, i) => sumarDias(`${mes}-01`, i));
  return { dias, vacias: (primero.getUTCDay() + 6) % 7 };
}

/**
 * Calendario en línea para elegir el día del turno: un solo control (antes eran 14 botones más un
 * campo de fecha aparte). Los días pasados y los que superan {@link DIAS_RESERVABLES} se ven pero
 * no se pueden elegir.
 *
 * Accesibilidad: es un *radio group* (un solo tab stop: el día elegido, o el primero habilitado
 * del mes). Flechas izquierda/derecha = día anterior/siguiente; arriba/abajo = semana;
 * Inicio/Fin = primer/último día habilitado del mes; RePág/AvPág = mes anterior/siguiente. Como
 * en el resto de los grupos, moverse también elige el día.
 */
export function CalendarioDias({ fecha, onFecha, hoy, diasReservables = DIAS_RESERVABLES }: { fecha: string; onFecha: (f: string) => void; hoy: string; diasReservables?: number }) {
  const ultimo = sumarDias(hoy, diasReservables - 1);
  const [mes, setMes] = useState(() => mesDe(fecha || hoy));
  const refs = useRef(new Map<string, HTMLButtonElement>());
  const enfocarTras = useRef<string | null>(null);

  // Si la fecha cambia desde afuera (URL, volver de un checkout), el mes visible la acompaña
  // (ajuste de estado durante el render, como recomienda React, en lugar de un efecto).
  const [fechaVista, setFechaVista] = useState(fecha);
  if (fecha !== fechaVista) {
    setFechaVista(fecha);
    if (fecha) setMes(mesDe(fecha));
  }

  // El foco se mueve después de renderizar (el día puede estar en otro mes).
  useEffect(() => {
    if (enfocarTras.current) {
      refs.current.get(enfocarTras.current)?.focus();
      enfocarTras.current = null;
    }
  });

  const { dias, vacias } = diasDelMes(mes);
  const habilitado = (f: string) => f >= hoy && f <= ultimo;
  const habilitados = dias.filter(habilitado);
  const tabStop = fecha && mesDe(fecha) === mes && habilitado(fecha) ? fecha : habilitados[0];
  const hayAnterior = mes > mesDe(hoy);
  const haySiguiente = mes < mesDe(ultimo);

  const elegir = (f: string) => {
    if (!habilitado(f)) return;
    enfocarTras.current = f;
    setMes(mesDe(f));
    onFecha(f);
  };

  const onKeyDown = (e: KeyboardEvent<HTMLButtonElement>, f: string) => {
    const destinos: Record<string, () => string | undefined> = {
      ArrowRight: () => sumarDias(f, 1),
      ArrowLeft: () => sumarDias(f, -1),
      ArrowDown: () => sumarDias(f, 7),
      ArrowUp: () => sumarDias(f, -7),
      Home: () => habilitados[0],
      End: () => habilitados.at(-1),
      PageDown: () => {
        const siguiente = diasDelMes(sumarMeses(mes, 1)).dias.find(habilitado);
        return siguiente;
      },
      PageUp: () => {
        const anterior = diasDelMes(sumarMeses(mes, -1)).dias.filter(habilitado);
        return anterior.at(-1);
      },
    };
    const destino = destinos[e.key]?.();
    if (destinos[e.key]) e.preventDefault();
    if (destino && habilitado(destino)) elegir(destino);
  };

  const botonMes = 'flex size-11 cursor-pointer items-center justify-center rounded-control text-primary transition-colors hover:bg-primary/5 disabled:cursor-not-allowed disabled:opacity-30 disabled:hover:bg-transparent';

  return (
    <div className="w-full max-w-sm rounded-card border border-borde bg-white p-3 sm:p-4">
      <div className="mb-2 flex items-center justify-between gap-2">
        <button type="button" className={botonMes} onClick={() => setMes(sumarMeses(mes, -1))} disabled={!hayAnterior} aria-label="Mes anterior">
          <ChevronLeft className="size-5" aria-hidden />
        </button>
        <p className="font-display text-lg font-bold" aria-live="polite">
          {capitalizar(formatoMes.format(new Date(`${mes}-01T00:00:00Z`)))}
        </p>
        <button type="button" className={botonMes} onClick={() => setMes(sumarMeses(mes, 1))} disabled={!haySiguiente} aria-label="Mes siguiente">
          <ChevronRight className="size-5" aria-hidden />
        </button>
      </div>

      <div className="grid grid-cols-7 text-center" aria-hidden>
        {DIAS_SEMANA.map((d) => (
          <abbr key={d.largo} title={d.largo} className="py-1 text-xs font-semibold text-primary/75 no-underline">
            {d.corto}
          </abbr>
        ))}
      </div>

      <div role="radiogroup" aria-label="Día" className="grid grid-cols-7 gap-y-1 text-center">
        {Array.from({ length: vacias }, (_, i) => (
          <span key={`v${i}`} aria-hidden />
        ))}
        {dias.map((f) => {
          const numero = Number(f.slice(8));
          const esHoy = f === hoy;
          if (!habilitado(f)) {
            return (
              <span key={f} aria-hidden className="flex h-11 items-center justify-center text-md text-primary/35 line-through decoration-primary/20">
                {numero}
              </span>
            );
          }
          const activo = f === fecha;
          return (
            <button
              key={f}
              ref={(el) => {
                if (el) refs.current.set(f, el);
                else refs.current.delete(f);
              }}
              type="button"
              role="radio"
              aria-checked={activo}
              tabIndex={f === tabStop ? 0 : -1}
              // WCAG 2.5.3: el nombre accesible incluye el número visible.
              aria-label={`${esHoy ? 'Hoy, ' : ''}${formatFechaLarga(f)}`}
              onClick={() => elegir(f)}
              onKeyDown={(e) => onKeyDown(e, f)}
              className={`relative mx-auto flex size-11 cursor-pointer items-center justify-center rounded-control text-md tabular-nums transition-colors ${
                activo ? 'bg-primary font-bold text-white' : `hover:bg-accent-suave ${esHoy ? 'font-bold text-accent-strong' : 'font-medium text-primary'}`
              }`}
            >
              {numero}
              {esHoy && <span aria-hidden className={`absolute bottom-1.5 size-1 rounded-full ${activo ? 'bg-accent' : 'bg-accent-strong'}`} />}
            </button>
          );
        })}
      </div>
    </div>
  );
}
