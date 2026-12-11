import { CalendarDays, Clock, Users } from 'lucide-react';
import { useMemo } from 'react';
import { useDisponibilidad, usePrestadores } from '../../api/publico';
import type { SlotDisponible } from '../../api/types';
import { Cargando, ErrorAlert, Vacio } from '../../components/ui/Estados';
import { Input } from '../../components/ui/Field';
import { formatFechaCorta, formatFechaLarga, formatHora, hoyArgentina, sumarDias } from '../../lib/format';
import { useNavegacionRoving } from '../../lib/useNavegacionRoving';

import { CUALQUIERA } from './slots';

export interface SlotElegido {
  horaInicio: string;
  horaFin: string;
  /** null = "cualquiera disponible" (lo asigna el backend). */
  empleadoId: string | null;
  empleadoNombre: string | null;
  duracionMinutos: number;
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
  dias = 14,
}: {
  negocioId: string;
  servicioId: string;
  empleadoId: string;
  fecha: string;
  seleccion: string | null;
  onEmpleado: (id: string) => void;
  onFecha: (f: string) => void;
  onSlot: (s: SlotElegido) => void;
  dias?: number;
}) {
  const prestadores = usePrestadores(negocioId, servicioId);
  const disponibilidad = useDisponibilidad(negocioId, servicioId, fecha || null, empleadoId || null);
  const hoy = hoyArgentina();
  const proximos = useMemo(() => Array.from({ length: dias }, (_, i) => sumarDias(hoy, i)), [hoy, dias]);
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
  const rovingDia = useNavegacionRoving({
    opciones: proximos,
    seleccionado: proximos.indexOf(fecha),
    onSeleccionar: onFecha,
  });
  const rovingHorario = useNavegacionRoving({
    opciones: opcionesHorario,
    seleccionado: opcionesHorario.findIndex((o) => o.clave === seleccion),
    onSeleccionar: (o) => onSlot(o.elegido),
  });

  return (
    <div className="space-y-5">
      <fieldset>
        <legend className="mb-2 flex items-center gap-2 text-sm font-semibold">
          <Users className="size-4" aria-hidden /> ¿Quién te atiende?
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
                  className={`rounded-lg border px-3 py-2 text-left text-sm ${activo ? 'border-primary bg-primary text-white' : 'border-primary/20 bg-white hover:border-primary/50'}`}
                >
                  <span className="block font-medium">{p.nombreCompleto}</span>
                  {p.especializacion && <span className={`block text-xs ${activo ? 'text-white/80' : 'text-primary/70'}`}>{p.especializacion}</span>}
                </button>
              );
            })}
          </div>
        )}
        {prestadores.data && prestadores.data.length === 0 && <p className="mt-2 text-sm text-primary/70">Por ahora nadie presta este servicio.</p>}
      </fieldset>

      <fieldset>
        <legend className="mb-2 flex items-center gap-2 text-sm font-semibold">
          <CalendarDays className="size-4" aria-hidden /> Día
        </legend>
        <div className="flex gap-2 overflow-x-auto pb-1" role="radiogroup" aria-label="Día">
          {proximos.map((f, i) => {
            const activo = f === fecha;
            const visible = f === hoy ? 'Hoy' : formatFechaCorta(f);
            return (
              <button
                key={f}
                type="button"
                role="radio"
                aria-checked={activo}
                {...rovingDia.propsOpcion(i)}
                // WCAG 2.5.3: el nombre accesible empieza con el texto visible ("Hoy", "Lun 14/12").
                aria-label={`${visible}, ${formatFechaLarga(f)}`}
                onClick={() => onFecha(f)}
                className={`shrink-0 rounded-lg border px-3 py-2 text-sm ${activo ? 'border-primary bg-primary text-white' : 'border-primary/20 bg-white hover:border-primary/50'}`}
              >
                {visible}
              </button>
            );
          })}
        </div>
        <div className="mt-2 max-w-xs">
          <Input etiqueta="Otra fecha" type="date" min={hoy} value={fecha} onChange={(e) => e.target.value && onFecha(e.target.value)} />
        </div>
      </fieldset>

      <section aria-labelledby="titulo-horarios">
        <h3 id="titulo-horarios" className="mb-2 flex items-center gap-2 text-sm font-semibold">
          <Clock className="size-4" aria-hidden /> Horarios libres {fecha && <span className="font-normal text-primary/70">· {formatFechaLarga(fecha)}</span>}
        </h3>
        {!fecha ? (
          <p className="text-sm text-primary/70">Elegí un día para ver los horarios.</p>
        ) : disponibilidad.isPending ? (
          <Cargando texto="Buscando horarios libres…" />
        ) : disponibilidad.error ? (
          <ErrorAlert error={disponibilidad.error} reintentar={() => void disponibilidad.refetch()} />
        ) : disponibilidad.data.slots.length === 0 ? (
          <Vacio titulo="No hay horarios libres ese día.">Probá con otro día o con otro prestador.</Vacio>
        ) : (
          <div className="grid grid-cols-3 gap-2 sm:grid-cols-4 md:grid-cols-6" role="radiogroup" aria-label="Horario">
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
                  className={`rounded-lg border px-2 py-2 text-sm ${activo ? 'border-accent bg-accent font-semibold text-primary' : 'border-primary/20 bg-white hover:border-accent'}`}
                >
                  <span className="block font-semibold">{formatHora(elegido.horaInicio)}</span>
                  {/* Sobre el fondo accent del horario elegido, /70 queda en 3,4:1: ahí va text-primary (5,8:1). */}
                  <span className={`block text-xs ${activo ? 'text-primary' : 'text-primary/70'}`}>{detalle}</span>
                </button>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
