import { CalendarHeart, CalendarPlus, MapPin } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useMisTurnos } from '../../api/cliente';
import type { Turno } from '../../api/types';
import { EstadoTurnoBadge } from '../../components/ui/Badge';
import { clasesBoton } from '../../components/ui/clases';
import { Card, PageHeader } from '../../components/ui/Card';
import { EstadoConsulta, Vacio } from '../../components/ui/Estados';
import { formatARS, formatFechaLarga, formatHora, hoyArgentina, capitalizar } from '../../lib/format';
import { AccionesTurnoCliente, PoliticaCancelacion } from './AccionesTurnoCliente';

const ACTIVOS = new Set(['PENDIENTE_PAGO', 'CONFIRMADO', 'EN_CURSO']);
const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];

function clasificar(turnos: Turno[]) {
  const hoy = hoyArgentina();
  const ordenAsc = (a: Turno, b: Turno) => `${a.fecha}${a.horaInicio}`.localeCompare(`${b.fecha}${b.horaInicio}`);
  const atencion = turnos.filter((t) => t.esperandoDecisionCliente);
  const proximos = turnos.filter((t) => !t.esperandoDecisionCliente && ACTIVOS.has(t.estado) && t.fecha >= hoy).sort(ordenAsc);
  const usados = new Set([...atencion, ...proximos].map((t) => t.id));
  const historial = turnos.filter((t) => !usados.has(t.id)).sort((a, b) => ordenAsc(b, a));
  return { atencion, proximos, historial };
}

export function MisTurnosPage() {
  const turnos = useMisTurnos();
  return (
    <div className="space-y-8">
      <PageHeader
        titulo="Mis turnos"
        descripcion="Acá ves tus reservas en todos los negocios de Milo. Tocá “Ver detalle” para reprogramar o cancelar un turno."
        acciones={
          <Link to="/" className={clasesBoton('acento')}>
            <CalendarPlus className="size-5" aria-hidden /> Reservar otro turno
          </Link>
        }
      />
      <EstadoConsulta
        consulta={turnos}
        vacio={
          <Vacio
            titulo="Todavía no tenés turnos."
            icono={CalendarHeart}
            accion={
              <Link to="/" className={clasesBoton('acento')}>
                <CalendarPlus className="size-5" aria-hidden /> Reservá el primero
              </Link>
            }
          >
            Elegí un negocio, un servicio y un horario libre. Te lleva menos de dos minutos.
          </Vacio>
        }
      >
        {(lista) => {
          const { atencion, proximos, historial } = clasificar(lista);
          return (
            <div className="space-y-10">
              {atencion.length > 0 && <Seccion titulo="Requieren tu decisión" ayuda="El prestador tuvo un imprevisto: elegí qué preferís hacer." turnos={atencion} />}
              <Seccion titulo="Próximos" turnos={proximos} vacio="No tenés turnos próximos." />
              {historial.length > 0 && <Seccion titulo="Historial" turnos={historial} />}
            </div>
          );
        }}
      </EstadoConsulta>
      <PoliticaCancelacion />
    </div>
  );
}

function Seccion({ titulo, ayuda, turnos, vacio }: { titulo: string; ayuda?: string; turnos: Turno[]; vacio?: string }) {
  return (
    <section aria-label={titulo}>
      <h2 className="text-2xl font-bold">{titulo}</h2>
      {ayuda && <p className="mt-1 text-md text-primary/75">{ayuda}</p>}
      {turnos.length === 0 ? (
        <p className="mt-3 rounded-control border border-dashed border-borde-fuerte bg-white p-4 text-md text-primary/75">{vacio}</p>
      ) : (
        <ul className="mt-4 grid gap-4 md:grid-cols-2 [&>li]:min-w-0">
          {turnos.map((t, i) => (
            <li key={t.id} className="animate-aparecer" style={{ animationDelay: `${Math.min(i, 4) * 40}ms` }}>
              <TarjetaTurno turno={t} />
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function TarjetaTurno({ turno }: { turno: Turno }) {
  const dia = Number(turno.fecha.slice(8, 10));
  const mes = MESES[Number(turno.fecha.slice(5, 7)) - 1] ?? '';
  return (
    <Card className={`flex h-full flex-col gap-4 ${turno.esperandoDecisionCliente ? 'border-warning ring-2 ring-warning/30' : ''}`}>
      <div className="flex items-start gap-4">
        {/* Fecha "calendario" decorativa: la fecha completa se lee en el texto de abajo. */}
        <div aria-hidden className="flex w-16 shrink-0 flex-col items-center overflow-hidden rounded-control border border-borde text-center">
          <span className="w-full bg-primary py-0.5 text-xs font-bold uppercase text-white">{mes}</span>
          <span className="py-1 text-2xl font-bold tabular-nums">{dia}</span>
        </div>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-start justify-between gap-2">
            <p className="text-lg font-bold leading-snug">{turno.servicioNombre}</p>
            <EstadoTurnoBadge estado={turno.estado} esperandoDecision={turno.esperandoDecisionCliente} />
          </div>
          <p className="text-md text-primary/75">
            {turno.negocioNombre} · con {turno.empleadoNombre}
          </p>
        </div>
      </div>
      <p className="text-md">
        {capitalizar(formatFechaLarga(turno.fecha))} · {formatHora(turno.horaInicio)} hs · <strong>{formatARS(turno.montoArs)}</strong>
      </p>
      <p className="flex items-start gap-2 text-sm text-primary/75">
        <MapPin className="mt-0.5 size-4 shrink-0 text-secondary-strong" aria-hidden />
        {turno.lugar}
      </p>
      <p className="text-xs text-primary/75">
        Código <span className="font-mono font-semibold">{turno.codigoReserva}</span>
      </p>
      <div className="mt-auto">
        <AccionesTurnoCliente turno={turno} />
      </div>
    </Card>
  );
}
