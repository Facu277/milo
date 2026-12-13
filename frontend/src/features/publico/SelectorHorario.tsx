import { Check } from 'lucide-react';
import { useDisponibilidad, usePrestadores } from '../../api/publico';
import type { SlotDisponible } from '../../api/types';
import { Cargando, ErrorAlert, Vacio } from '../../components/ui/Estados';
import { formatFechaLarga, formatHora, hoyArgentina } from '../../lib/format';
import { useNavegacionRoving } from '../../lib/useNavegacionRoving';

import { CalendarioDias, DIAS_RESERVABLES } from './CalendarioDias';
import { CUALQUIERA } from './slots';

export interface SlotElegido {
  horaInicio: string;
  horaFin: string;
  /** null = "cualquiera disponible" (lo asigna el backend). */
  empleadoId: string | null;
  empleadoNombre: string | null;
  duracionMinutos: number;
}

/** Número de paso decorativo junto a los títulos del flujo de reserva (el Stepper ya lo anuncia). */
export function NumeroPaso({ n, hecho = false }: { n: number; hecho?: boolean }) {
  return (
    <span aria-hidden className={`flex size-9 shrink-0 items-center justify-center rounded-full text-md font-bold ${hecho ? 'bg-accent text-primary' : 'bg-primary text-white'}`}>
      {hecho ? <Check className="size-5" strokeWidth={3} /> : n}
    </span>
  );
}

/** Slots de "cualquiera disponible": uno por horario, con la cantidad de prestadores libres. */
function agruparPorHorario(slots: SlotDisponible[]) {
  const mapa = new Map<string, { slot: SlotDisponible; cantidad: number }>();
  for (const s of slots) {
    const previo = mapa.get(s.horaInicio);
    if (previo) previo.cantidad += 1;
    else mapa.set(s.horaInicio, { slot: s, cantidad: 1 });
  }
  return [...mapa.values()].sort((a, b) => a.slot.horaInicio.localeCompare(b.slot.horaInicio));
}

/**
 * Paso "prestador → día → horario libre real" (portal público y reprogramación). Es
 * controlado: el estado vive en la página (en la URL), así sobrevive al ir a iniciar sesión.
 */
export function SelectorHorario({
  negocioId,
  servicioId,
  empleadoId,
  fecha,
  seleccion,
  onEmpleado,
  onFecha,
  onSlot,
  dias = DIAS_RESERVABLES,
  pasoInicial,
}: {
  negocioId: string;
  servicioId: string;
  empleadoId: string;
  fecha: string;
  seleccion: string | null;
  onEmpleado: (id: string) => void;
  onFecha: (f: string) => void;
  onSlot: (s: SlotElegido) => void;
  /** Días hacia adelante que se pueden elegir (hoy incluido). */
  dias?: number;
  /** En el portal de reservas: numera los grupos (prestador = pasoInicial, día y horario = pasoInicial + 1). */
  pasoInicial?: number;
}) {
  const prestadores = usePrestadores(negocioId, servicioId);
  const disponibilidad = useDisponibilidad(negocioId, servicioId, fecha || null, empleadoId || null);
  const hoy = hoyArgentina();
  const cualquiera = empleadoId === CUALQUIERA;

  const opcionesPrestador = [{ id: CUALQUIERA, nombreCompleto: 'Cualquiera disponible', especializacion: null }, ...(prestadores.data ?? [])];
  const opcionesHorario: { clave: string; elegido: SlotElegido; detalle: string }[] = !disponibilidad.data
    ? []
    : cualquiera
      ? agruparPorHorario(disponibilidad.data.slots).map(({ slot, cantidad }) => ({
          clave: `*|${slot.horaInicio}`,
          elegido: { horaInicio: slot.horaInicio, horaFin: slot.horaFin, empleadoId: null, empleadoNombre: null, duracionMinutos: slot.duracionMinutos },
          detalle: cantidad === 1 ? slot.empleadoNombre : `${cantidad} disponibles`,
        }))
      : disponibilidad.data.slots.map((slot) => ({
          clave: `${slot.empleadoId}|${slot.horaInicio}`,
          elegido: { horaInicio: slot.horaInicio, horaFin: slot.horaFin, empleadoId: slot.empleadoId, empleadoNombre: slot.empleadoNombre, duracionMinutos: slot.duracionMinutos },
          detalle: `${slot.duracionMinutos} min`,
        }));

  // Cada grupo es un solo tab stop; las flechas mueven y seleccionan (ARIA APG "Radio Group").
  const rovingPrestador = useNavegacionRoving({
    opciones: opcionesPrestador,
    seleccionado: opcionesPrestador.findIndex((p) => p.id === empleadoId),
    onSeleccionar: (p) => onEmpleado(p.id),
  });
  const rovingHorario = useNavegacionRoving({
    opciones: opcionesHorario,
    seleccionado: opcionesHorario.findIndex((o) => o.clave === seleccion),
    onSeleccionar: (o) => onSlot(o.elegido),
  });

  return (
    <div className="space-y-7">
      <fieldset className="min-w-0">
        <legend className="mb-3 flex items-center gap-3 text-lg font-bold">
          {pasoInicial ? <NumeroPaso n={pasoInicial} /> : null} ¿Quién te atiende?
        </legend>
        {prestadores.isPending ? (
          <Cargando texto="Buscando prestadores…" />
        ) : prestadores.error ? (
          <ErrorAlert error={prestadores.error} reintentar={() => void prestadores.refetch()} />
        ) : (
          <div className="flex flex-wrap gap-2" role="radiogroup" aria-label="Prestador">
            {opcionesPrestador.map((p, i) => {
              const activo = empleadoId === p.id;
              return (
                <button
                  key={p.id || 'cualquiera'}
                  type="button"
                  role="radio"
                  aria-checked={activo}
                  {...rovingPrestador.propsOpcion(i)}
                  onClick={() => onEmpleado(p.id)}
                  className={`min-h-12 rounded-control border-2 px-4 py-2 text-left text-md transition-colors ${activo ? 'border-primary bg-primary text-white' : 'border-borde bg-white hover:border-primary/50'}`}
                >
                  <span className="block font-semibold">{p.nombreCompleto}</span>
                  {p.especializacion && <span className={`block text-sm ${activo ? 'text-white/85' : 'text-primary/75'}`}>{p.especializacion}</span>}
                </button>
              );
            })}
          </div>
        )}
        {prestadores.data && prestadores.data.length === 0 && <p className="mt-2 text-md text-primary/75">Por ahora nadie presta este servicio.</p>}
      </fieldset>

      {/* Día y horario van juntos: en pantallas anchas, el calendario a la izquierda y los horarios del día elegido a la derecha. */}
      <div className="grid gap-7 lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)] lg:gap-8">
        <fieldset className="min-w-0">
          <legend className="mb-3 flex items-center gap-3 text-lg font-bold">
            {pasoInicial ? <NumeroPaso n={pasoInicial + 1} /> : null} Día
          </legend>
          <CalendarioDias fecha={fecha} onFecha={onFecha} hoy={hoy} diasReservables={dias} />
        </fieldset>

        <section aria-labelledby="titulo-horarios">
          <h3 id="titulo-horarios" className="mb-3 flex min-h-9 flex-wrap items-center gap-x-2 gap-y-1 text-lg font-bold">
            Horarios libres {fecha && <span className="font-medium text-primary/75">del {formatFechaLarga(fecha)}</span>}
          </h3>
          {!fecha ? (
            <p className="text-md text-primary/75">Elegí un día para ver los horarios.</p>
          ) : disponibilidad.isPending ? (
            <Cargando texto="Buscando horarios libres…" />
          ) : disponibilidad.error ? (
            <ErrorAlert error={disponibilidad.error} reintentar={() => void disponibilidad.refetch()} />
          ) : disponibilidad.data.slots.length === 0 ? (
            <Vacio titulo="No hay horarios libres ese día.">Probá con otro día o con otro prestador.</Vacio>
          ) : (
            <div className="grid grid-cols-[repeat(auto-fill,minmax(7.5rem,1fr))] gap-2" role="radiogroup" aria-label="Horario">
              {opcionesHorario.map(({ clave, elegido, detalle }, i) => {
                const activo = seleccion === clave;
                return (
                  <button
                    key={clave}
                    type="button"
                    role="radio"
                    aria-checked={activo}
                    {...rovingHorario.propsOpcion(i)}
                    onClick={() => onSlot(elegido)}
                    className={`min-h-16 min-w-0 rounded-control border-2 px-2 py-2 transition-colors ${activo ? 'border-accent-strong bg-accent text-primary' : 'border-borde bg-white hover:border-accent'}`}
                  >
                    <span className="block text-lg font-bold tabular-nums">{formatHora(elegido.horaInicio)}</span>
                    {/* Sobre el fondo accent del horario elegido, /70 queda en 3,4:1: ahí va text-primary (5,8:1). */}
                    <span className={`block truncate text-xs ${activo ? 'font-semibold text-primary' : 'text-primary/75'}`}>{detalle}</span>
                  </button>
                );
              })}
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
